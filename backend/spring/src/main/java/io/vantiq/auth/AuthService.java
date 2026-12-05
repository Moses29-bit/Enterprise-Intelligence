package io.vantiq.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {
    private final OrganisationRepository organisations;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final String ipHashSecret;
    private final PasswordResetDelivery passwordResetDelivery;
    private final String passwordResetUrl;

    public AuthService(
            OrganisationRepository organisations,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            JdbcTemplate jdbcTemplate,
            PasswordResetDelivery passwordResetDelivery,
            @Value("${app.security.ip-hash-secret:${JWT_SECRET:}}") String ipHashSecret,
            @Value("${app.password-reset.url:http://localhost:5173/reset-password}") String passwordResetUrl
    ) {
        this.organisations = organisations;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
        this.ipHashSecret = ipHashSecret;
        this.passwordResetDelivery = passwordResetDelivery;
        this.passwordResetUrl = passwordResetUrl;
    }

    @Transactional
    public AuthDtos.AuthUser register(AuthDtos.RegisterRequest request) {
        PasswordPolicy.validate(request.password(), "password");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "email_unavailable");
        }

        String slugBase = request.organisation_name().trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-");
        slugBase = slugBase.replaceAll("^-|-$", "");
        if (slugBase.isBlank()) slugBase = "organisation";
        String slug = slugBase.substring(0, Math.min(100, slugBase.length())) + "-" + UUID.randomUUID().toString().substring(0, 8);

        Organisation organisation = organisations.save(new Organisation(
                request.organisation_name().trim(), slug));
        User user = users.save(new User(
                organisation, email, passwordEncoder.encode(request.password()), request.name().trim()));

        jdbcTemplate.update(
                "INSERT INTO roles(organisation_id, name, description, is_system, created_at) "
                        + "VALUES (?, 'Organisation Owner', 'Organisation administrator', false, now())",
                organisation.getId());
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE organisation_id=? AND name='Organisation Owner'",
                Long.class, organisation.getId());
        jdbcTemplate.update("INSERT INTO user_roles(user_id, role_id, created_at) VALUES (?, ?, now())",
                user.getId(), roleId);
        assignOwnerPermissions(roleId);
        return publicUser(user);
    }

    @Transactional
    public AuthDtos.AuthUser login(AuthDtos.LoginRequest request, HttpServletRequest httpRequest) {
        PasswordPolicy.validateLoginPassword(request.password());
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        enforceThrottle(email, httpRequest);

        User user = users.findByEmail(email).orElse(null);
        Organisation organisation = user == null ? null : user.getOrganisation();
        boolean organisationActive = organisation == null || "active".equals(organisation.getStatus());
        boolean valid = user != null
                && "active".equals(user.getStatus())
                && organisationActive
                && passwordEncoder.matches(request.password(), user.getPasswordHash());

        if (!valid) {
            recordFailure(email, httpRequest);
            jdbcTemplate.update(
                    "INSERT INTO login_history(organisation_id, user_id, email, status, ip_hash, created_at) "
                            + "VALUES (?, ?, ?, 'failed', ?, now())",
                    organisation == null ? null : organisation.getId(),
                    user == null ? null : user.getId(),
                    email,
                    hmacSha256(ipHashSecret, "login-ip|" + httpRequest.getRemoteAddr()));
            throw new BadCredentialsException("invalid_credentials");
        }

        clearThrottle(email, httpRequest);
        user.setLastLoginAt(OffsetDateTime.now());
        users.save(user);
        jdbcTemplate.update(
                "INSERT INTO login_history(organisation_id, user_id, email, status, ip_hash, created_at) "
                        + "VALUES (?, ?, ?, 'success', ?, now())",
                organisation == null ? null : organisation.getId(),
                user.getId(),
                email,
                hmacSha256(ipHashSecret, "login-ip|" + httpRequest.getRemoteAddr()));

        HttpSession oldSession = httpRequest.getSession(false);
        if (oldSession != null) oldSession.invalidate();
        HttpSession session = httpRequest.getSession(true);

        AuthDtos.AuthUser publicUser = publicUser(user);
        List<SimpleGrantedAuthority> authorities = publicUser.permissions().stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
        authorities = new ArrayList<>(authorities);

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(publicUser.email(), null, authorities);
        authentication.setDetails(new AuthPrincipal(user.getId(), organisation == null ? null : organisation.getId()));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        session.setAttribute("VANTIQ_USER_ID", user.getId());
        session.setAttribute("VANTIQ_ORGANISATION_ID", organisation == null ? null : organisation.getId());
        session.setAttribute("VANTIQ_SESSION_VERSION", user.getSessionVersion());
        long now = OffsetDateTime.now().toEpochSecond();
        session.setAttribute("VANTIQ_ISSUED_AT", now);
        session.setAttribute("VANTIQ_LAST_ACTIVITY", now);
        return publicUser;
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthUser currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        Object userIdValue = session.getAttribute("VANTIQ_USER_ID");
        if (!(userIdValue instanceof Number number)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        User user = users.findById(number.longValue()).orElse(null);
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        if (!"active".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is not active.");
        }
        Organisation organisation = user.getOrganisation();
        if (organisation != null && !"active".equals(organisation.getStatus())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organisation is not active.");
        }
        Object sessionVersion = session.getAttribute("VANTIQ_SESSION_VERSION");
        if (!(sessionVersion instanceof Number storedVersion) || storedVersion.intValue() != user.getSessionVersion()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session is no longer active.");
        }
        return publicUser(user);
    }

    @Transactional
    public void changePassword(Long userId, AuthDtos.ChangePasswordRequest request, HttpServletRequest httpRequest) {
        PasswordPolicy.validate(request.new_password(), "new_password");
        PasswordPolicy.validateLoginPassword(request.current_password());
        User user = users.findById(userId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required."));
        if (!passwordEncoder.matches(request.current_password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "current_password_invalid");
        }
        user.setPasswordHash(passwordEncoder.encode(request.new_password()));
        user.setSessionVersion(user.getSessionVersion() + 1);
        users.save(user);
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE user_id=?", userId);
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.setAttribute("VANTIQ_SESSION_VERSION", user.getSessionVersion());
            session.setAttribute("VANTIQ_USER_ID", user.getId());
            long now = OffsetDateTime.now().toEpochSecond();
            session.setAttribute("VANTIQ_ISSUED_AT", now);
            session.setAttribute("VANTIQ_LAST_ACTIVITY", now);
        }
    }

    @Transactional
    public void requestPasswordReset(AuthDtos.ForgotPasswordRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        var user = users.findByEmail(email).orElse(null);
        if (user == null
                || !"active".equals(user.getStatus())
                || (user.getOrganisation() != null && !"active".equals(user.getOrganisation().getStatus()))) {
            return;
        }
        if (!passwordResetDelivery.isConfigured()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Password reset delivery is not configured.");
        }
        String token = UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "");
        String tokenHash = sha256(token);
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE user_id=?", user.getId());
        jdbcTemplate.update(
                "INSERT INTO password_reset_tokens(user_id, token_hash, expires_at, created_at) "
                        + "VALUES (?, ?, now() + interval '30 minutes', now())",
                user.getId(), tokenHash);
        String separator = passwordResetUrl.contains("?") ? "&" : "?";
        try {
            passwordResetDelivery.send(email, passwordResetUrl + separator + "token=" + token);
        } catch (RuntimeException exception) {
            jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE user_id=?", user.getId());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Password reset delivery is temporarily unavailable.");
        }
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest request, HttpServletRequest httpRequest) {
        PasswordPolicy.validate(request.password(), "password");
        if (!request.token().matches("[a-fA-F0-9]{64}")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "reset_token_invalid");
        }
        Long userId = jdbcTemplate.query(
                "SELECT user_id FROM password_reset_tokens "
                        + "WHERE token_hash=? AND used_at IS NULL AND expires_at > now()",
                resultSet -> resultSet.next() ? resultSet.getLong(1) : null,
                sha256(request.token()));
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "reset_token_invalid");
        }
        User user = users.findById(userId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "reset_token_invalid"));
        if (!"active".equals(user.getStatus())
                || (user.getOrganisation() != null && !"active".equals(user.getOrganisation().getStatus()))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "reset_token_invalid");
        }
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setSessionVersion(user.getSessionVersion() + 1);
        users.save(user);
        jdbcTemplate.update(
                "UPDATE password_reset_tokens SET used_at=now() "
                        + "WHERE user_id=? AND used_at IS NULL",
                userId);
        HttpSession session = httpRequest.getSession(false);
        if (session != null) session.invalidate();
    }

    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object userValue = session.getAttribute("VANTIQ_USER_ID");
            Object versionValue = session.getAttribute("VANTIQ_SESSION_VERSION");
            if (userValue instanceof Number userNumber
                    && versionValue instanceof Number storedVersion) {
                var user = users.findById(userNumber.longValue()).orElse(null);
                if (user == null
                        || !"active".equals(user.getStatus())
                        || storedVersion.intValue() != user.getSessionVersion()
                        || (user.getOrganisation() != null
                                && !"active".equals(user.getOrganisation().getStatus()))) {
                    session.invalidate();
                    throw new ResponseStatusException(
                            HttpStatus.UNAUTHORIZED,
                            "Your session has expired. Sign in again.");
                }
            }
        }
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
    }

    @Transactional
    public Map<String, Object> updateAccountStatus(
            Long targetUserId,
            AuthDtos.StatusRequest request,
            HttpServletRequest httpRequest
    ) {
        Long actorUserId = sessionUserId(httpRequest);
        Long actorOrganisationId = sessionOrganisationId(httpRequest);
        requirePermission(actorUserId, "users.manage");

        if (!List.of("active", "inactive", "suspended").contains(request.status())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }
        if (actorUserId.equals(targetUserId) && !"active".equals(request.status())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "self_suspension_forbidden");
        }

        Map<String, Object> target = jdbcTemplate.queryForMap(
                "SELECT id, organisation_id, status FROM users WHERE id=?",
                targetUserId);
        Long targetOrganisationId = target.get("organisation_id") == null
                ? null : ((Number) target.get("organisation_id")).longValue();
        if (actorOrganisationId == null || !actorOrganisationId.equals(targetOrganisationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "account_not_found");
        }

        if (!"active".equals(request.status())) {
            Integer ownerCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM user_roles ur "
                            + "JOIN roles r ON r.id=ur.role_id "
                            + "WHERE ur.user_id=? AND r.organisation_id=? AND r.name='Organisation Owner'",
                    Integer.class, targetUserId, actorOrganisationId);
            if (ownerCount != null && ownerCount > 0) {
                Integer otherOwners = jdbcTemplate.queryForObject(
                        "SELECT COUNT(DISTINCT u.id) FROM users u "
                                + "JOIN user_roles ur ON ur.user_id=u.id "
                                + "JOIN roles r ON r.id=ur.role_id "
                                + "WHERE u.organisation_id=? AND u.id<>? AND u.status='active' "
                                + "AND r.organisation_id=? AND r.name='Organisation Owner'",
                        Integer.class, actorOrganisationId, targetUserId, actorOrganisationId);
                if (otherOwners == null || otherOwners == 0) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "last_owner_required");
                }
            }
        }

        int updated = jdbcTemplate.update(
                "UPDATE users SET status=?, session_version=session_version+1, updated_at=now() "
                        + "WHERE id=? AND organisation_id=?",
                request.status(), targetUserId, actorOrganisationId);
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "account_not_found");
        }
        return Map.of(
                "id", targetUserId,
                "status", request.status(),
                "organisation_id", actorOrganisationId);
    }

    @Transactional
    public Map<String, Object> updateAccountRoles(
            Long targetUserId,
            AuthDtos.RolesRequest request,
            HttpServletRequest httpRequest
    ) {
        Long actorUserId = sessionUserId(httpRequest);
        Long actorOrganisationId = sessionOrganisationId(httpRequest);
        requirePermission(actorUserId, "users.manage");
        if (actorOrganisationId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "tenant_required");
        }
        if (actorUserId.equals(targetUserId)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "self_role_change_forbidden");
        }
        if (request.role_ids() == null || request.role_ids().size() > 10) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
        }

        Map<String, Object> target = jdbcTemplate.queryForMap(
                "SELECT id, organisation_id FROM users WHERE id=?",
                targetUserId);
        Long targetOrganisationId = target.get("organisation_id") == null
                ? null : ((Number) target.get("organisation_id")).longValue();
        if (!actorOrganisationId.equals(targetOrganisationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "account_not_found");
        }

        for (Long roleId : request.role_ids()) {
            if (roleId == null || roleId < 1) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
            }
            Integer validRole = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM roles WHERE organisation_id=? AND id=?",
                    Integer.class, actorOrganisationId, roleId);
            if (validRole == null || validRole != 1) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "validation_failed");
            }
        }

        Integer ownerRoleId = jdbcTemplate.query(
                "SELECT id FROM roles WHERE organisation_id=? AND name='Organisation Owner'",
                resultSet -> resultSet.next() ? resultSet.getInt(1) : null,
                actorOrganisationId);
        boolean requestsOwner = ownerRoleId != null && request.role_ids().contains(ownerRoleId.longValue());
        if (ownerRoleId != null && !requestsOwner) {
            Integer ownerCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(DISTINCT u.id) FROM users u "
                            + "JOIN user_roles ur ON ur.user_id=u.id "
                            + "JOIN roles r ON r.id=ur.role_id "
                            + "WHERE u.organisation_id=? AND u.id<>? AND u.status='active' "
                            + "AND r.organisation_id=? AND r.name='Organisation Owner'",
                    Integer.class, actorOrganisationId, targetUserId, actorOrganisationId);
            Integer targetIsOwner = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id "
                            + "WHERE ur.user_id=? AND r.id=?",
                    Integer.class, targetUserId, ownerRoleId);
            if ((ownerCount == null || ownerCount == 0) && targetIsOwner != null && targetIsOwner > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "last_owner_required");
            }
        }

        jdbcTemplate.update("DELETE FROM user_roles WHERE user_id=? "
                + "AND role_id IN (SELECT id FROM roles WHERE organisation_id=?)",
                targetUserId, actorOrganisationId);
        for (Long roleId : request.role_ids()) {
            jdbcTemplate.update(
                    "INSERT INTO user_roles(user_id, role_id, created_at) VALUES (?, ?, now()) "
                            + "ON CONFLICT DO NOTHING",
                    targetUserId, roleId);
        }

        List<String> roleNames = jdbcTemplate.queryForList(
                "SELECT r.name FROM roles r JOIN user_roles ur ON ur.role_id=r.id "
                        + "WHERE ur.user_id=? AND r.organisation_id=?",
                String.class, targetUserId, actorOrganisationId);
        return Map.of(
                "user_id", targetUserId,
                "roles", roleNames);
    }

    private Long sessionUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        Object value = session.getAttribute("VANTIQ_USER_ID");
        if (!(value instanceof Number number)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return number.longValue();
    }

    private Long sessionOrganisationId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return null;
        Object value = session.getAttribute("VANTIQ_ORGANISATION_ID");
        return value instanceof Number number ? number.longValue() : null;
    }

    private void requirePermission(Long userId, String permission) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT p.id) FROM permissions p "
                        + "JOIN role_permissions rp ON rp.permission_id=p.id "
                        + "JOIN user_roles ur ON ur.role_id=rp.role_id "
                        + "WHERE ur.user_id=? AND (p.code=? OR p.code='platform.users.manage')",
                Integer.class, userId, permission);
        if (count == null || count == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "forbidden");
        }
    }

    private AuthDtos.AuthUser publicUser(User user) {
        Organisation organisation = user.getOrganisation();
        AuthDtos.OrganisationSummary organisationSummary = organisation == null ? null :
                new AuthDtos.OrganisationSummary(
                        organisation.getId(), organisation.getName(),
                        organisation.getSlug(), organisation.getStatus());
        List<String> roles = organisation == null
                ? jdbcTemplate.queryForList(
                        "SELECT r.name FROM roles r JOIN user_roles ur ON ur.role_id=r.id "
                                + "WHERE ur.user_id=? AND r.organisation_id IS NULL",
                        String.class, user.getId())
                : jdbcTemplate.queryForList(
                        "SELECT r.name FROM roles r JOIN user_roles ur ON ur.role_id=r.id "
                                + "WHERE ur.user_id=? AND r.organisation_id=?",
                        String.class, user.getId(), organisation.getId());
        List<String> permissions = jdbcTemplate.queryForList(
                "SELECT DISTINCT p.code FROM permissions p "
                        + "JOIN role_permissions rp ON rp.permission_id=p.id "
                        + "JOIN user_roles ur ON ur.role_id=rp.role_id "
                        + "WHERE ur.user_id=?",
                String.class, user.getId());
        return new AuthDtos.AuthUser(
                user.getId(), user.getEmail(), user.getFullName(), user.getStatus(),
                organisationSummary, roles, permissions);
    }

    private void enforceThrottle(String email, HttpServletRequest request) {
        String bucket = throttleBucket(email, request);
        String result = jdbcTemplate.query(
                "SELECT failed_attempts, locked_until FROM login_attempts WHERE bucket_hash=?",
                resultSet -> resultSet.next()
                        ? resultSet.getInt("failed_attempts") + "|" +
                        (resultSet.getTimestamp("locked_until") == null ? "" :
                                resultSet.getTimestamp("locked_until").toInstant().toString())
                        : null,
                bucket);
        if (result != null && !result.endsWith("|")) {
            String[] parts = result.split("\\|", 2);
            if (!parts[1].isBlank() &&
                    OffsetDateTime.parse(parts[1]).isAfter(OffsetDateTime.now())) {
                throw new LockedException("login_throttled");
            }
        }
    }

    private void recordFailure(String email, HttpServletRequest request) {
        String bucket = throttleBucket(email, request);
        java.sql.Timestamp now = java.sql.Timestamp.from(java.time.Instant.now());
        java.sql.Timestamp windowCutoff = java.sql.Timestamp.from(
                java.time.Instant.now().minus(java.time.Duration.ofMinutes(15)));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT failed_attempts, window_started_at, locked_until "
                        + "FROM login_attempts WHERE bucket_hash=?",
                bucket);
        int failed = 1;
        java.sql.Timestamp lockedUntil = null;
        if (!rows.isEmpty()) {
            Map<String, Object> row = rows.get(0);
            int existing = ((Number) row.get("failed_attempts")).intValue();
            Object windowObject = row.get("window_started_at");
            java.sql.Timestamp windowStarted = windowObject instanceof java.sql.Timestamp timestamp
                    ? timestamp : null;
            Object lockedObject = row.get("locked_until");
            java.sql.Timestamp existingLocked = lockedObject instanceof java.sql.Timestamp timestamp
                    ? timestamp : null;
            if (windowStarted == null || windowStarted.before(windowCutoff)) {
                failed = 1;
            } else {
                failed = existing + 1;
            }
            if (existingLocked != null && existingLocked.after(now)) {
                lockedUntil = existingLocked;
            }
            if (failed >= 5) {
                lockedUntil = java.sql.Timestamp.from(java.time.Instant.now().plus(java.time.Duration.ofMinutes(15)));
            }
            jdbcTemplate.update(
                    "UPDATE login_attempts SET failed_attempts=?, window_started_at=?, "
                            + "locked_until=?, updated_at=? WHERE bucket_hash=?",
                    failed, windowStarted == null || windowStarted.before(windowCutoff) ? now : windowStarted,
                    lockedUntil, now, bucket);
        } else {
            jdbcTemplate.update(
                    "INSERT INTO login_attempts(bucket_hash,failed_attempts,window_started_at,"
                            + "locked_until,updated_at) VALUES (?,1,?,NULL,?)",
                    bucket, now, now);
        }
        if (failed >= 5) throw new LockedException("login_throttled");
    }

    private void clearThrottle(String email, HttpServletRequest request) {
        jdbcTemplate.update("DELETE FROM login_attempts WHERE bucket_hash=?", throttleBucket(email, request));
    }

    private String throttleBucket(String email, HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return hmacSha256(ipHashSecret, "email-ip|" + email + "|" + ip);
    }

    private void assignOwnerPermissions(Long roleId) {
        for (String code : List.of(
                "finance.read", "finance.write", "operations.read", "operations.write",
                "risks.read", "reports.read", "decisions.manage", "connect.manage",
                "documents.read", "documents.upload", "integrations.manage",
                "users.manage", "data.import")) {
            jdbcTemplate.update(
                    "MERGE INTO permissions AS target "
                            + "USING (VALUES (?, ?)) AS source(code, description) "
                            + "ON target.code=source.code "
                            + "WHEN MATCHED THEN UPDATE SET description=source.description "
                            + "WHEN NOT MATCHED THEN INSERT (code, description, created_at) "
                            + "VALUES (source.code, source.description, now())",
                    code, "VANTIQ application permission");
            Long permissionId = jdbcTemplate.queryForObject(
                    "SELECT id FROM permissions WHERE code=?", Long.class, code);
            jdbcTemplate.update(
                    "INSERT INTO role_permissions(role_id, permission_id, created_at) "
                            + "VALUES (?, ?, now())",
                    roleId, permissionId);
        }
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to initialize SHA-256.", exception);
        }
    }

    private static String hmacSha256(String secret, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to initialize login throttle secret.", exception);
        }
    }

    public record AuthPrincipal(Long userId, Long organisationId) {}
}
