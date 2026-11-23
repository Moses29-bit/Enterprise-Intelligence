# Task 001 - Frozen Behavior Baseline

## Scope

This baseline is read-only with respect to application source. No PHP source, Spring source, React source, migrations, or data were edited during baseline capture.

## Git and Worktree State

- Branch: `feat/cpanel-backend`
- Upstream: `origin/feat/cpanel-backend`
- Pre-existing dirty files: 37 generated `.class` files under `backend/spring/target/`
- Pre-existing untracked files: `.github/modernize/php-to-spring-neon/plan.md` and `.github/modernize/php-to-spring-neon/.metadata/tasks.json`
- No pre-existing source-file modifications were observed at baseline.

## PHP Behavior Authority

Primary sources:
- `backend/src/Application.php`
- `backend/src/Http/Router.php`
- `backend/src/Http/AuthController.php`
- `backend/src/Http/AccountController.php`
- `backend/src/Http/BusinessController.php`
- `backend/src/Http/LedgerController.php`
- `backend/src/Http/EnterpriseWorkflowController.php`
- `backend/src/Http/DataWorkspaceController.php`
- `backend/src/Http/EventStreamController.php`
- `backend/src/Http/OutboxController.php`
- `backend/src/Service/*.php`
- `backend/src/Repository/*.php`
- `backend/src/Security/*.php`
- `database/migrations/*.php`
- `tests/*.php`

The PHP router has 71 registered method/path pairs. `GET /api/health` and `GET /api/events/stream` are additional surfaces. The complete legacy inventory is preserved in `VANTIQ_API_COMPATIBILITY_INVENTORY.md`.

## Frozen Contracts

- JSON success: `{"success":true,"data":{...},"error":null}`
- JSON failure: `{"success":false,"data":null,"error":{"code":"...","message":"...","details":null,"reference_id":"..."}}`
- Authentication: HttpOnly session cookie, not JWT
- Mutating requests: CSRF header plus session cookie
- Field convention: snake_case request/response fields
- Tenant ownership: derive organisation ID from authenticated principal; never trust cross-tenant IDs
- PHP-compatible password hashes: legacy encoder in `LegacyPhpPasswordEncoder`
- Password reset: anti-enumeration success, expiring token, single use
- Login failure: throttling and login history
- Uploads: 15 MB multipart limit; only document/import upload endpoints accept multipart
- Blob downloads: byte response for import templates
- SSE: `GET /api/events/stream` with event IDs and last-event resume

## Baseline Scope Gaps

- `database/migrations/001_authentication.php` through `007_invoice_credits.php` are PHP schema migrations, not a complete 51-table inventory.
- The schema dump/incomplete data source is explicitly not an implementation authority.
- Spring currently implements health, partial registration/login/current-user/logout/password/reset endpoints, legacy password encoding, and tenant guard foundations.
- The inventory records 73 legacy surfaces; all Java routes except health and partial auth are not parity implementations.
- No Java route, frontend route, or test should claim data migration or production Neon cutover.

## Tool and Environment Evidence

- Java: Oracle JDK 27.0
- Maven: 3.9.11
- Node: v26.13.0
- npm: 11.20.0 (invoked through `npm.cmd`; PowerShell `npm.ps1` is execution-policy blocked)
- PHP CLI: unavailable on PATH
- Docker CLI/daemon: unavailable
- Remote/production Neon: not configured or accessed

## Test Baseline

- Spring: `mvn test`
- Result: BUILD SUCCESS
- Tests: 6 total, 5 passed, 1 skipped (Neon remote test), 0 failures
- Frontend: `npm.cmd test`
- Result: exit 0
- PHP: not runnable because `php` is not available on PATH
- Docker: no Docker CLI/daemon, so no Testcontainers or containerized PostgreSQL
- The Neon remote test remains environment-gated and was skipped.

## Test Notes

The frontend canonical `test` script currently performs TypeScript type checking only. No Playwright browser suite is present. Docker is unavailable, and PHP CLI is unavailable; runtime validation must use H2/local test data or mocks where the plan permits.

## Upstream Artifacts Consumed

- `plan.md`
- `.metadata/tasks.json`
- `VANTIQ_API_COMPATIBILITY_INVENTORY.md`
- PHP source and test inventory
- Spring source and test inventory
- React API inventory

## Evidence Mapping

- Plan implementation sequence -> baseline frozen before source edits
- API inventory 73 surfaces -> PHP router and inventory cross-reference
- Security guardrails -> PHP session/CSRF/auth source and Spring partial implementation
- Neon constraints -> no production URL or credential used
