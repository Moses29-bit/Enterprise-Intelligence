package io.vantiq.api;

import io.vantiq.auth.AuthDtos;
import io.vantiq.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class OrganisationAdminController {
    private final JdbcTemplate jdbcTemplate;

    public OrganisationAdminController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/organisation")
    public ApiResponse<Map<String, Object>> organisation(HttpServletRequest request) {
        Long organisationId = requireTenant(request);
        Map<String, Object> organisation = jdbcTemplate.queryForMap(
                "SELECT id,name,slug,status,created_at,updated_at "
                        + "FROM organisations WHERE id=?",
                organisationId);
        return ApiResponse.ok(Map.of("organisation", lowerCaseKeys(organisation)));
    }

    @PatchMapping("/organisation")
    @Transactional
    public ApiResponse<Map<String, Object>> updateOrganisation(
            @Valid @RequestBody AuthDtos.OrganisationUpdateRequest input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request);
        if (input.name() == null && input.status() == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        if (input.name() != null) {
            String name = input.name().trim();
            if (name.isEmpty() || name.length() > 180) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
            }
            jdbcTemplate.update(
                    "UPDATE organisations SET name=?, updated_at=now() WHERE id=?",
                    name, organisationId);
        }
        if (input.status() != null) {
            if (!List.of("active", "inactive", "suspended").contains(input.status())) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
            }
            jdbcTemplate.update(
                    "UPDATE organisations SET status=?, updated_at=now() WHERE id=?",
                    input.status(), organisationId);
        }
        Map<String, Object> organisation = jdbcTemplate.queryForMap(
                "SELECT id,name,slug,status,updated_at FROM organisations WHERE id=?",
                organisationId);
        return ApiResponse.ok(Map.of("organisation", lowerCaseKeys(organisation)));
    }

    @GetMapping("/permissions")
    public ApiResponse<Map<String, Object>> permissions(HttpServletRequest request) {
        requireTenant(request);
        List<Map<String, Object>> permissions = jdbcTemplate.queryForList(
                "SELECT id,code,description FROM permissions ORDER BY code");
        return ApiResponse.ok(Map.of("permissions", permissions));
    }

    @PostMapping("/roles")
    @Transactional
    public ApiResponse<Map<String, Object>> createRole(
            @Valid @RequestBody AuthDtos.RoleCreateRequest input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request);
        String name = input.name() == null ? "" : input.name().trim();
        if (name.isEmpty() || name.length() > 120) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        List<Long> permissionIds = input.permission_ids() == null ? List.of() : input.permission_ids();
        Long roleId = insertRole(organisationId, name,
                input.description() == null ? null : input.description().trim());
        replaceRolePermissions(roleId, organisationId, permissionIds);
        return ApiResponse.ok(Map.of("role",
                Map.of("id", roleId, "name", name,
                        "description", input.description() == null ? "" : input.description().trim())));
    }

    @PutMapping("/roles/{id}/permissions")
    @Transactional
    public ApiResponse<Map<String, Object>> replacePermissions(
            @PathVariable("id") Long roleId,
            @Valid @RequestBody AuthDtos.RolePermissionsRequest input,
            HttpServletRequest request
    ) {
        Long organisationId = requireTenant(request);
        replaceRolePermissions(roleId, organisationId, input.permission_ids());
        return ApiResponse.ok(Map.of("role_id", roleId, "permission_ids", input.permission_ids()));
    }

    private Long insertRole(Long organisationId, String name, String description) {
        org.springframework.jdbc.support.GeneratedKeyHolder keyHolder =
                new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            java.sql.PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO roles(organisation_id,name,description,is_system,created_at) "
                            + "VALUES (?,?,?,?,now())",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, organisationId);
            statement.setString(2, name);
            statement.setString(3, description);
            statement.setBoolean(4, false);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) throw new IllegalStateException("Role insert did not return an identifier.");
        return key.longValue();
    }

    private void replaceRolePermissions(Long roleId, Long organisationId, List<Long> permissionIds) {
        Integer roleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM roles WHERE id=? AND organisation_id=?",
                Integer.class, roleId, organisationId);
        if (roleCount == null || roleCount != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "role_not_found");
        }
        jdbcTemplate.update("DELETE FROM role_permissions WHERE role_id=?", roleId);
        for (Long permissionId : permissionIds) {
            if (permissionId == null || permissionId < 1) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
            }
            Integer permissionCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM permissions WHERE id=?", Integer.class, permissionId);
            if (permissionCount == null || permissionCount != 1) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
            }
            jdbcTemplate.update(
                    "INSERT INTO role_permissions(role_id,permission_id,created_at) "
                            + "VALUES (?,?,now())",
                    roleId, permissionId);
        }
    }

    private Long requireTenant(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        Object organisationValue = session.getAttribute("VANTIQ_ORGANISATION_ID");
        Object userValue = session.getAttribute("VANTIQ_USER_ID");
        if (!(organisationValue instanceof Number organisation)
                || !(userValue instanceof Number user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "tenant_required");
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT p.id) FROM permissions p "
                        + "JOIN role_permissions rp ON rp.permission_id=p.id "
                        + "JOIN user_roles ur ON ur.role_id=rp.role_id "
                        + "WHERE ur.user_id=? AND p.code='users.manage'",
                Integer.class, user.longValue());
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "forbidden");
        }
        return organisation.longValue();
    }

    private static Map<String, Object> lowerCaseKeys(Map<String, Object> row) {
        Map<String, Object> normalized = new java.util.LinkedHashMap<>();
        row.forEach((key, value) -> normalized.put(
                key.toLowerCase(java.util.Locale.ROOT), value));
        return normalized;
    }
}
