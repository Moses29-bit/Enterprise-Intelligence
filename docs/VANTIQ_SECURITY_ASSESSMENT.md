# VANTIQ — Security Assessment

**Assessment date:** 2026-12-03  
**Scope:** Static review of repository security paths and read-only Neon project/branch metadata. This is not a penetration test, production review, or certification. No credentials or business row data are included.

## Executive assessment

The PHP implementation includes meaningful controls: session authentication, CSRF-aware request handling, permission checks, organization-scoped queries, parameterized PDO access, and audit/event records. The React API client is configured for credentialed requests and the PHP CSRF contract. These are positive findings, but they do not prove every endpoint or tenant boundary is safe under adversarial use.

The Spring migration target has release-blocking identity-state gaps: business authorization does not consistently revalidate account status, session version, and organization status; password-reset requests can return a success-shaped response without a delivery service. The Spring sale path also has a concurrency flaw affecting inventory integrity. The inspected Neon metadata indicates weak network/branch guardrails; authentication remains required, and this finding does **not** establish public unauthenticated database access.

**Overall security disposition: remediation and verification required before production deployment or cutover.**

## Findings

| ID | Finding | Severity | Evidence and impact | Required action |
|---|---|---|---|---|
| SEC-01 | Spring business requests do not uniformly validate current account/session/organization state | **High** | `backend/spring/.../TenantScopedApiController.java` and shared tenant guard resolve identity/tenant/permissions, but do not reproduce the PHP middleware's current user status, session-version, and organization-active checks on every request. A disabled account or revoked session may continue to access protected operations. | Centralize a per-request security principal and state checks; revoke/invalidate sessions on account or organization changes; add tests for disabled users, old session versions, removed membership, and inactive organizations. |
| SEC-02 | Password reset can indicate instructions were sent without an implemented delivery path | **High** | `backend/spring/src/main/java/io/vantiq/auth/AuthService.java` creates/stores a hashed random token, but a delivery integration was not found. The response can imply delivery. | Implement a secure delivery provider and token expiry/single use; rate-limit requests; avoid account enumeration; test success and delivery failure. |
| SEC-03 | Neon branch/network protections are not configured in inspected project metadata | **High** | Project metadata indicated `block_public_connections=false` and an empty IP allowlist; inspected production and test branches were not marked protected. This means connection/network and change guardrails are not evidenced. It does not mean the database is unauthenticated or compromised. | Confirm exposure policy with the database owner; enable appropriate network restrictions and branch protection; use least-privilege credentials; review and rotate any credentials through approved procedures. |
| SEC-04 | Test branch inherits from production and may contain production-derived data | **High** | `vantiq-phase3d-test` was a child of `production`, with `init_source=parent-data`. No row values were queried; data sanitization is unknown. | Treat as potentially sensitive until classified; restrict access, create a sanitized branch/workflow if needed, document retention, and verify no sensitive data is exposed to test users. |
| SEC-05 | Spring stock update is vulnerable to concurrent oversell | **High** | The sale controller checks stock and later decrements without the PHP conditional-update guarantee. Concurrent requests can pass the same initial stock check. | Make decrement atomic/transactional and test races against PostgreSQL. |
| SEC-06 | Financial amount handling uses floating-point in PHP | **High** | `EnterpriseWorkflowRepository.php`, `LedgerRepository.php`, and `BusinessRepository.php` cast DECIMAL values to `float`; `DECIMAL(18,2)` permits values beyond exact double precision. No misposted transaction was observed. | Use exact decimal/minor-unit calculations, define rounding rules, and add boundary and workflow reconciliation tests. |
| SEC-07 | Rate limiting and abuse controls are not demonstrated across public authentication/import routes | **Medium** | No repository-wide rate-limit implementation or deployed edge policy was verified. Authentication reset/login and file-import surfaces are abuse-sensitive. | Add/test throttling, lockout/backoff, upload limits, and alerting at the application or trusted edge; document the enforcement point. |
| SEC-08 | File upload safety is incomplete or unverified | **Medium** | `DataWorkspaceService.php` implements upload/extraction and credential/file handling; malware scanning, decompression-bomb defenses, and production proxy size limits were not demonstrated. | Enforce allowlisted formats, size/expansion limits, content sniffing, private storage, malware scanning, and authorization on every read; test hostile samples safely. |
| SEC-09 | Production secrets management and key rotation are unverified | **Medium** | PHP connector credentials use encryption support; Spring/database credentials are environment/configuration-driven. No production secret-store configuration or key-rotation evidence was established. | Use a managed secret store, separate environments, rotate encryption keys with a migration plan, and prevent secrets from logs/build artifacts. |
| SEC-10 | Security test coverage is incomplete | **Medium** | Focused permission/tenant tests exist, but no browser auth suite, full cross-tenant API matrix, DAST, or production configuration scan was run. | Add isolated API tests for every route/role/tenant, CSRF/session expiry, upload paths, and security headers; run in CI. |

## Control review

| Control area | Assessment |
|---|---|
| Authentication | PHP session login and password handling exist; Spring has login/registration/reset routes. Account lifecycle equivalence and reset delivery require remediation. Production identity configuration is not verified. |
| Authorization / RBAC | PHP permission checks and tenant scopes exist. Spring has guards but needs uniform state checks and endpoint-by-endpoint authorization tests. |
| Tenant isolation | Scoped repository access and composite tenant relationships exist in the source/schema. No live adversarial cross-tenant test was run. |
| CSRF and CORS | Frontend uses credentials and CSRF for the PHP session contract. Deployment origins and Spring CORS behavior must be checked against actual production hosts; production configuration was not tested. |
| SQL injection | Reviewed PHP paths use PDO parameterization and Spring uses JDBC binding in the observed code. No confirmed injection finding was established; dynamic SQL and all routes still need security tests. |
| XSS | React's standard rendering reduces common HTML injection risk. No browser/DAST or stored-content review was performed; do not treat as verified immunity. |
| File security | Upload/extraction exists; scanning, lifecycle, authorization, and deployed limits are not demonstrated. |
| Secrets / encryption | Connector credential encryption support exists; key custody, rotation, and production secret-store configuration are unverified. Never place secrets in audit artifacts. |
| Rate limiting | No comprehensive application or edge policy was verified. |
| Audit logging | Audit records exist, but completeness, retention, integrity, alerting, and access review are unverified. |
| Database exposure | Available Neon metadata shows no IP allowlist and public connections are not blocked. Authentication is still required; no unauthorized access was tested or inferred. |

## Verification limits and release requirements

- Production database settings, production secrets, network paths, runtime headers, and hosting controls were not accessed.
- No penetration test, dependency CVE scan, DAST, browser security test, or malicious-file test was performed.
- Do not use the inherited test branch for sensitive test data until its classification/access controls are confirmed.
- Before release, require: current-session revocation tests, full tenant/RBAC matrix, reset-delivery tests, upload-security tests, restricted DB connectivity, secrets review, dependency scanning, and an independent security retest of the remediated Spring API.

Related issues: VTIQ-02 through VTIQ-05, VTIQ-08, VTIQ-16, and VTIQ-17 in the [technical debt register](VANTIQ_TECHNICAL_DEBT_REGISTER.md).
