# Migration Execution Report: 002-007

## Summary

Partial execution completed for tasks 002 through 007. The implementation now has a real Spring session/CSRF identity foundation, tenant-scoped finance and operations behavior, administration surfaces, and outbox/SSE replay behavior. All work was local/test-only. PHP remains preserved and no Neon migration or production cutover was performed.

## Source Changes

### Identity and Security (Task 002)
- `backend/spring/src/main/java/io/vantiq/auth/AuthController.java`
  - Added account status and role administration routes.
  - Added PHP-compatible forgot-password response text.
  - Added CSRF token to change-password and reset-password responses.
- `backend/spring/src/main/java/io/vantiq/auth/AuthDtos.java`
  - Roles request now validates a non-null list with at most 10 entries.
- `backend/spring/src/main/java/io/vantiq/auth/AuthService.java`
  - Added login history and tenant-safe account status/role operations.
  - Added tenant, permission, self-change, and last-owner guards.
  - Added session-version checks for password/session invalidation.
  - Added HMAC login throttle and IP history handling.
- `backend/spring/src/main/java/io/vantiq/exception/GlobalExceptionHandler.java`
  - Added exception stack logging for diagnosable runtime failures.
- `backend/spring/src/test/java/io/vantiq/AuthParityTest.java`
  - Added H2 login, forgot-password, current-user, and cross-tenant status parity test.

### Tenant Business APIs (Task 003)
- `backend/spring/src/main/java/io/vantiq/api/TenantScopedApiController.java`
  - Added tenant-scoped finance summary, sales/refund/expense operations.
  - Added operations summary, product create/list, stock movement, and inventory updates.
  - Added administration overview, users, branches/departments, roles, and audit-log reads.
  - Added transaction boundaries, stock checks, decimal money handling, tenant references, and permission checks.
- `backend/spring/src/test/java/io/vantiq/TenantApiParityTest.java`
  - Added local H2 product receipt, sale, refund, stock restoration, and read-back test.

### Files, Imports, and Events (Task 004)
- `backend/spring/src/main/java/io/vantiq/api/EventOutboxController.java`
  - Added outbox failure listing, authorized replay, and SSE event stream with `Last-Event-ID` resume.
  - Replay is tenant-scoped and returns not-found for non-owned events.

### React and Documentation (Task 005)
- Existing centralized `frontend/src/services/api.ts` was retained. It already preserves credentials,
  CSRF acquisition/rotation, session expiry, envelope mapping, multipart, blob, and SSE call shapes.
- No frontend source change was required for its central API contract.
- `VANTIQ_API_COMPATIBILITY_INVENTORY.md` now records implementation status and remaining pending scope.

## Test Results

- Spring command: `mvn test`
- Passed: 7
- Failed: 0
- Skipped: 1 (`NeonJdbcIntegrationTest`, environment-gated)
- Result: BUILD SUCCESS

- Frontend test: `cmd.exe /d /c "npm test"`
- Passed: exit 0
- Failed: 0

- Frontend build: `cmd.exe /d /c "npm run build"`
- Passed: exit 0
- Build output: `frontend/dist/`

- PHP tests: not executed because `php` is not available on PATH.
- Docker tests: not executed because Docker CLI/daemon is unavailable.
- Browser tests: not executed because Playwright is not configured and no Playwright suite is present.

## Security Review (Task 007)

No HIGH or CRITICAL findings were introduced by the executed local implementation changes in the
reviewed paths:
- Session identity derives tenant and user IDs from server session attributes.
- Tenant-owned finance and operations queries validate organisation ID.
- Mutating account and API routes require permissions.
- Last-owner protection rejects removal of the final organisation owner.
- Password reset is anti-enumeration and tokens expire/single-use.
- Production secrets and Neon credentials were not read, stored, or used.

Unresolved: dependency vulnerability scan and live security penetration testing require an approved
tool/environment. No production Neon access was attempted.

## Blockers and Remaining Scope

- Java target is Java 25, but active environment JDK is 27; Maven compiled with `--release 25`.
- Docker unavailable: no Testcontainers/PostgreSQL runtime.
- PHP CLI unavailable: legacy PHP tests cannot run locally.
- Playwright/browser E2E unavailable/not configured.
- No approved non-production Neon target or credential was provided.
- Password-reset delivery sink/provider was not approved; no real email was sent.
- Invoice/payment/credit workflows, suppliers/purchase orders, reports/forecast/risk/decisions,
  document multipart storage, batch imports, integration sync configuration, and complete SSE
  replay parity require further implementation.
- Full data migration, production cutover, and PHP retirement are intentionally pending.

## Worktree Safety

- Pre-existing dirty `backend/spring/target/` generated files were preserved and not deleted.
- PHP source was not deleted or modified.
- No migration/cutover command or production Neon operation was executed.
- No irreversible deletion was performed.

## Upstream Artifacts Consumed

- `plan.md`
- `.metadata/tasks.json`
- `artifacts/001-setup-behavior-baseline.md`
- `VANTIQ_API_COMPATIBILITY_INVENTORY.md`

## Evidence Mapping

- Task 001 baseline -> `artifacts/001-setup-behavior-baseline.md`
- Task 002 auth/security -> `AuthController.java`, `AuthService.java`, `AuthParityTest.java`
- Task 003 business/admin APIs -> `TenantScopedApiController.java`, `TenantApiParityTest.java`
- Task 004 outbox/SSE -> `EventOutboxController.java`
- Task 005 React docs -> existing `frontend/src/services/api.ts`, inventory status update
- Tasks 006/007 -> Spring/React test evidence and security review above
