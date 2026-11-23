package io.vantiq.api;

import io.vantiq.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class EventOutboxController {
    private final JdbcTemplate jdbcTemplate;

    public EventOutboxController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/admin/outbox/failures")
    public ApiResponse<Map<String, Object>> failures(HttpServletRequest request) {
        Long organisationId = requireTenant(request, "users.manage");
        List<Map<String, Object>> failures = jdbcTemplate.queryForList(
                "SELECT event_id,event_type,status,attempts,last_error,next_attempt_at,created_at "
                        + "FROM outbox_events WHERE organisation_id=? AND status='failed' "
                        + "ORDER BY created_at DESC",
                organisationId);
        return ApiResponse.ok(Map.of("failures", failures));
    }

    @PostMapping("/admin/outbox/events/{eventId}/replay")
    @Transactional
    public ApiResponse<Map<String, Object>> replay(
            @PathVariable("eventId") UUID eventId,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "users.manage");
        int updated = jdbcTemplate.update(
                "UPDATE outbox_events SET status='pending', attempts=0, last_error=NULL, "
                        + "updated_at=now() WHERE organisation_id=? AND event_id=?",
                organisationId, eventId);
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "event_not_found");
        }
        return ApiResponse.ok(Map.of("event_id", eventId.toString(), "status", "pending"));
    }

    @GetMapping("/events/stream")
    public SseEmitter stream(
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request, "integrations.manage");
        SseEmitter emitter = new SseEmitter(0L);
        try {
            UUID resumeAfter = null;
            if (lastEventId != null && !lastEventId.isBlank()) {
                try {
                    resumeAfter = UUID.fromString(lastEventId);
                } catch (IllegalArgumentException ignored) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_last_event_id");
                }
            }
            List<Map<String, Object>> events;
            if (resumeAfter == null) {
                events = jdbcTemplate.queryForList(
                        "SELECT event_id,event_type,payload_json,created_at "
                                + "FROM outbox_events WHERE organisation_id=? "
                                + "ORDER BY created_at DESC LIMIT 100",
                        organisationId);
            } else {
                events = jdbcTemplate.queryForList(
                        "SELECT event_id,event_type,payload_json,created_at "
                                + "FROM outbox_events WHERE organisation_id=? "
                                + "AND created_at > (SELECT created_at FROM outbox_events "
                                + "WHERE organisation_id=? AND event_id=?)",
                        organisationId, organisationId, resumeAfter);
            }
            for (Map<String, Object> event : events) {
                String id = event.get("event_id").toString();
                String type = event.get("event_type").toString();
                Object payload = event.get("payload_json");
                emitter.send(SseEmitter.event().id(id).name(type).data(payload == null ? "{}" : payload));
            }
            emitter.complete();
        } catch (IOException exception) {
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    private Long requireTenant(HttpServletRequest request, String permission) {
        HttpSession session = request.getSession(false);
        if (session == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        Object orgValue = session.getAttribute("VANTIQ_ORGANISATION_ID");
        Object userValue = session.getAttribute("VANTIQ_USER_ID");
        if (!(orgValue instanceof Number organisation) || !(userValue instanceof Number user)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT p.id) FROM permissions p "
                        + "JOIN role_permissions rp ON rp.permission_id=p.id "
                        + "JOIN user_roles ur ON ur.role_id=rp.role_id "
                        + "WHERE ur.user_id=? AND p.code=?",
                Integer.class, user.longValue(), permission);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "forbidden");
        }
        return organisation.longValue();
    }
}
