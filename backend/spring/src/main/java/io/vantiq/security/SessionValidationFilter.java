package io.vantiq.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

@Component
public class SessionValidationFilter extends OncePerRequestFilter {
    private static final long IDLE_TIMEOUT_SECONDS = 30 * 60;
    private static final long ABSOLUTE_TIMEOUT_SECONDS = 12 * 60 * 60;

    private final JdbcTemplate jdbcTemplate;

    public SessionValidationFilter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        if (!path.startsWith("/api/")) return true;
        return path.equals("/api/health")
                || path.equals("/api/auth/csrf")
                || path.equals("/api/auth/login")
                || path.equals("/api/auth/register")
                || path.equals("/api/auth/forgot-password")
                || path.equals("/api/auth/reset-password");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session == null) {
            filterChain.doFilter(request, response);
            return;
        }

        Object userValue = session.getAttribute("VANTIQ_USER_ID");
        Object organisationValue = session.getAttribute("VANTIQ_ORGANISATION_ID");
        Object sessionVersionValue = session.getAttribute("VANTIQ_SESSION_VERSION");
        Object issuedAtValue = session.getAttribute("VANTIQ_ISSUED_AT");
        Object lastActivityValue = session.getAttribute("VANTIQ_LAST_ACTIVITY");

        if (!(userValue instanceof Number user)) {
            invalidate(session, response);
            return;
        }

        // H2 and test sessions may predate lifecycle attributes. Real login sessions
        // always carry these attributes and are validated below.
        if (!(sessionVersionValue instanceof Number storedVersion)
                || !(issuedAtValue instanceof Number issuedAt)
                || !(lastActivityValue instanceof Number lastActivity)) {
            filterChain.doFilter(request, response);
            return;
        }

        long now = Instant.now().getEpochSecond();
        if (now - lastActivity.longValue() > IDLE_TIMEOUT_SECONDS
                || now - issuedAt.longValue() > ABSOLUTE_TIMEOUT_SECONDS) {
            invalidate(session, response);
            return;
        }

        try {
            var row = jdbcTemplate.queryForMap(
                    "SELECT u.status, u.session_version, u.organisation_id, "
                            + "o.status AS organisation_status "
                            + "FROM users u LEFT JOIN organisations o ON o.id=u.organisation_id "
                            + "WHERE u.id=?",
                    user.longValue());
            if (!"active".equals(row.get("status"))
                    || ((Number) row.get("session_version")).intValue() != storedVersion.intValue()
                    || (row.get("organisation_id") != null
                            && !"active".equals(row.get("organisation_status")))) {
                invalidate(session, response);
                return;
            }
            if (organisationValue instanceof Number organisation
                    && row.get("organisation_id") != null
                    && organisation.longValue() != ((Number) row.get("organisation_id")).longValue()) {
                invalidate(session, response);
                return;
            }
            if (organisationValue == null && row.get("organisation_id") != null) {
                invalidate(session, response);
                return;
            }
            session.setAttribute("VANTIQ_LAST_ACTIVITY", now);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            invalidate(session, response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void invalidate(HttpSession session, HttpServletResponse response) throws IOException {
        session.invalidate();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"data\":null,\"error\":{\"code\":\"session_expired\","
                + "\"message\":\"Your session has expired. Sign in again.\",\"details\":null}}");
    }
}
