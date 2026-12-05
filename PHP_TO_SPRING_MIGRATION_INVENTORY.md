# VANTIQ PHP-to-Spring Migration Inventory

**Inventory date:** 2026-12-05
**Scope:** Entire repository PHP surface, including entry points, controllers, services, repositories, security, migrations, CLI utilities, tests, and tooling.
**Evidence basis:** Repository source, existing audit reports, route registry, and Spring source. This is an implementation and migration inventory, not production runtime verification.

## Discovery Summary

- PHP application files: 74.
- PHP router registrations: 71.
- Additional PHP API surfaces: `/health` and `/events/stream`, for 73 total.
- Spring mapped operations: 32.
- Spring route-shape coverage: 32 of 73 (43.8%), without evidence of behavioral parity.
- PHP remains the behavioral reference for all domains that Spring has not been verified to match.
- No PHP file was deleted or modified during this inventory.

## Status Definitions

| Status | Meaning |
|---|---|
| NOT STARTED | No Spring implementation or executable parity test exists. |
| IN PROGRESS | Partial Spring code exists, but a workflow or contract is incomplete. |
| IMPLEMENTED | Spring source exists, but verification is incomplete. |
| TESTED | Focused Spring tests pass against the implementation. |
| VERIFIED | PHP/Spring behavior, data state, tenant isolation, and frontend compatibility are demonstrated. |
| BLOCKED | Required source data, credentials, provider, or external environment is unavailable. |

## PHP File Inventory

| Original PHP path | Purpose / business rules | Dependencies | API routes or non-API role | Tables used | Frontend consumer | Proposed Spring equivalent | Status | Verification |
|---|---|---|---|---|---|---|---|---|
| `api/index.php` | Public API bootstrap; config/database bootstrap, global exception envelope, database-failure handling | bootstrap, Config, Request, Database, Logger, Application | `/api/*`, `/api/health` | runtime database-dependent | all API callers | Spring Boot entry/controller advice/filter chain | TESTED | Health and Spring test suite; PHP CLI unavailable locally |
| `login.php` | Legacy login-page entry/deployment fallback | PHP session/API environment | no JSON route | users, organisations, sessions | login page only | retire after frontend/Spring auth cutover | NOT STARTED | browser E2E pending |
| `backend/bootstrap.php` | Composer/PSR-4 and fallback autoloader | Composer, application classes | application bootstrap | none | none | Maven/Spring component scan | TESTED | Spring build |
| `backend/services/DemoDataService.php` | Demo-data seeding and operational fixture generation | PDO, Config | CLI/service only | multiple tenant, business, and intelligence tables | demo screens | controlled test fixtures/seed profile only; no mock production data | BLOCKED | no production seed verification |
| `backend/src/Application.php` | Central route composition, security headers, CORS, CSRF, middleware, controller wiring | all application classes | 71 router routes plus health/SSE | most application tables | all modules | modular controllers, security filters, exception handlers | IN PROGRESS | partial Spring MVC tests |
| `backend/src/Config/Config.php` | Environment/configuration parsing and validation | environment/.env | configuration only | none | none | `application.yml`, typed configuration properties | IMPLEMENTED | configuration tests pending |
| `backend/src/Http/AccountController.php` | Tenant account status and role assignment API behavior | AuthMiddleware, AccountService | account status/roles | users, roles, user_roles | administration | Account administration service/controller | TESTED | `AuthParityTest` |
| `backend/src/Http/AuthController.php` | Login, registration, logout, current user, password reset/change | AuthService, AuthMiddleware, SessionManager | auth routes | users, organisations, reset/login tables | login/register/settings | `AuthController`, `AuthService` | TESTED | 8 auth parity tests; real SMTP delivery not available |
| `backend/src/Http/BusinessController.php` | Finance, operations, reports, intelligence, decisions, admin summary, documents/import entry routes | BusinessService, auth/permission middleware | 16+ summary/business/admin routes | broad business tables | dashboards/admin/connect/risk/decisions | domain controllers/services | IN PROGRESS | partial summary tests |
| `backend/src/Http/Controller.php` | Shared controller/auth helpers | auth middleware/session | controller base behavior | runtime tenant tables | all protected modules | shared security/TenantAccessGuard | IN PROGRESS | tenant guard tests |
| `backend/src/Http/DataWorkspaceController.php` | Documents, uploads, import batches, templates, integration configuration/sync | DataWorkspaceService, auth/permission middleware | documents/import/integration routes | documents, imports, integrations, outbox | document/import/integration screens | data-workspace domain modules | NOT STARTED | no Spring workflow tests |
| `backend/src/Http/EnterpriseWorkflowController.php` | Invoices, payments, credits, customers, suppliers, purchase orders | EnterpriseWorkflowService | finance/invoice/procurement routes | invoice, customer, supplier, PO, stock tables | finance/operations | finance and procurement domain modules | NOT STARTED | no Spring invoice/procurement tests |
| `backend/src/Http/EventStreamController.php` | Cursor/bounded SSE event delivery | AuthMiddleware, Role, OutboxRepository | `GET /events/stream` | outbox_events, users, roles | global event client | persistent Spring SSE service | IMPLEMENTED | only batch-SSE test/partial local tests |
| `backend/src/Http/LedgerController.php` | Sales, stock, expenses, financial reporting | LedgerService/auth/permissions | finance/operations/report routes | sales, stock, expenses, products, ledger tables | finance/operations/reports | finance and inventory services/controllers | IN PROGRESS | H2 tenant business tests |
| `backend/src/Http/OutboxController.php` | Failed event listing and replay | OutboxRepository | admin outbox routes | outbox_events | administration | EventOutboxController/service | TESTED | Spring outbox tests |
| `backend/src/Http/Request.php` | Request parsing, JSON/multipart detection, headers, limits | PHP globals | HTTP infrastructure | none | all mutation/upload callers | Spring `HttpServletRequest`, DTO validation, multipart | IMPLEMENTED | controller validation tests pending |
| `backend/src/Http/Response.php` | Stable `{success,data,error}` envelope | PHP JSON/header functions | all JSON APIs | none | all API callers | `ApiResponse`, `GlobalExceptionHandler` | TESTED | auth/business H2 tests |
| `backend/src/Http/Router.php` | Method/path route dispatch and exception wrapping | Logger, Response | all 71 routes | route-dependent | all API callers | Spring MVC mappings | IMPLEMENTED | route parity tests pending |
| `backend/src/Http/Validator.php` | Shared input validation primitives | PHP string/data utilities | controller input validation | none | form/API consumers | Jakarta Bean Validation/custom validators | IN PROGRESS | DTO and controller tests pending |
| `backend/src/Infrastructure/Database.php` | PDO connection, transaction/setup configuration | PDO, Config | database infrastructure | all tables | none | Spring DataSource/JdbcTemplate/JPA | TESTED | Neon schema test/partial |
| `backend/src/Infrastructure/Logger.php` | Structured application/security exception logs | PHP filesystem/logger config | operational logging | audit_logs/log sink | none | SLF4J structured logging/audit service | IMPLEMENTED | log tests absent |
| `backend/src/Model/Organisation.php` | Organisation domain record | database repository | auth/admin | organisations | organisation fields | Organisation entity | TESTED | auth repository tests |
| `backend/src/Model/User.php` | User domain record and status/session fields | database repository | auth/admin | users | current user/admin users | User entity | TESTED | auth tests |
| `backend/src/Repository/AuditRepository.php` | Append audit records and tenant audit reads | PDO | admin/audit/business mutations | audit_logs | audit views | audit repository/service | IN PROGRESS | audit read test pending |
| `backend/src/Repository/BaseRepository.php` | PDO tenant/error helpers and shared SQL behavior | PDO | repository infrastructure | runtime tenant tables | none | JdbcTemplate/JPA repositories/base guards | IN PROGRESS | guard tests |
| `backend/src/Repository/BusinessRepository.php` | KPI summaries, product/category/sale/expense/report/intelligence/risk/decision data | PDO | finance/operations/reports/intelligence | sales, expenses, products, forecasts, risk, scenarios, imports | dashboards/reports/risk/decisions | domain repositories and query services | IN PROGRESS | partial summary tests |
| `backend/src/Repository/DataWorkspaceRepository.php` | Documents, imports, integration records and sync/outbox writes | PDO | document/import/integration routes | documents, imports, integrations, sync runs, outbox | document/import/integration screens | data-workspace repositories/adapters | NOT STARTED | no Spring tests |
| `backend/src/Repository/EnterpriseWorkflowRepository.php` | Invoice, payment, credit/refund, customer, supplier, PO transaction logic | PDO, stock/expense tables | finance/procurement | invoice*, customers, suppliers, POs, stock, sales | finance/operations | finance/procurement repositories/services | NOT STARTED | no Spring workflow tests |
| `backend/src/Repository/LedgerRepository.php` | Sales, stock movements, expenses, financial reports and ledger-adjacent writes | PDO | ledger finance/operations/report routes | sales, sale_items, stock_movements, expenses, products | finance/operations/reports | finance/inventory repositories/services | IN PROGRESS | partial H2 tests |
| `backend/src/Repository/LoginAttemptRepository.php` | HMAC bucket login throttling and lock state | PDO, Config | login | login_attempts | login | password/IP throttling service/repository | TESTED | auth parity tests |
| `backend/src/Repository/LoginHistoryRepository.php` | Login success/failure history | PDO | login/security audit | login_history | administration/security | auth audit/login history repository | TESTED | auth parity tests |
| `backend/src/Repository/OrganisationRepository.php` | Organisation lookup/create/update and tenant lifecycle | PDO | register/admin | organisations | auth/admin | OrganisationRepository/entity | TESTED | auth tests |
| `backend/src/Repository/OutboxRepository.php` | Transactional outbox enqueue, failure, dispatch and replay | PDO | outbox/events/background | outbox_events, event_notifications | admin/events | outbox repository/scheduler/service | IN PROGRESS | replay tests; persistent dispatch pending |
| `backend/src/Repository/PasswordResetRepository.php` | Hashed expiring single-use reset token lifecycle | PDO | forgot/reset password | password_reset_tokens | reset password | reset-token repository/service | IMPLEMENTED | token tests absent |
| `backend/src/Repository/RoleRepository.php` | Roles, permissions, role assignment checks | PDO | auth/admin/permissions | roles, permissions, role_permissions, user_roles | auth/admin | Role/Permission entities/repositories | TESTED | tenant/role tests |
| `backend/src/Repository/UserRepository.php` | User lookup, status, session version, login updates | PDO | auth/account/admin | users | auth/admin | UserRepository/entity | TESTED | auth tests |
| `backend/src/Security/AuthMiddleware.php` | Session user/organisation/account/session-version enforcement | PDO, SessionManager | protected routes | users, organisations | all protected modules | centralized authentication/principal guard | IN PROGRESS | partial `/me` tests |
| `backend/src/Security/CsrfMiddleware.php` | CSRF token validation for state-changing requests | session | mutating API routes | none | frontend mutation interceptor | Spring CSRF repository/filter | TESTED | H2 CSRF tests |
| `backend/src/Security/PermissionMiddleware.php` | Database-backed role/permission authorization | RoleRepository | protected routes | roles, permissions, role_permissions, user_roles | all role-filtered screens | Spring Security + guard/permission service | IN PROGRESS | partial guard tests |
| `backend/src/Security/SessionManager.php` | HttpOnly cookie session lifecycle/config | PHP session, Config | login/logout/change-password | session metadata only | auth client | HttpSession/SecurityContext | TESTED | auth tests |
| `backend/src/Service/AccountService.php` | Account status and role assignment rules, last-owner protection | PDO repositories/audit | account admin routes | users, roles, user_roles, audit_logs | administration | AuthService account operations | TESTED | `AuthParityTest` |
| `backend/src/Service/AuditLogger.php` | Audit event formatting/append behavior | PDO/repository | business/security mutations | audit_logs | audit log UI | audit service/aspect | IN PROGRESS | no append parity suite |
| `backend/src/Service/AuthService.php` | Registration, login, logout, throttling, reset/change password, session revocation | PDO, repositories, SessionManager, delivery | auth routes | users, organisations, login/reset tables | auth | AuthService | TESTED | auth tests; reset delivery implementation requires approved SMTP environment |
| `backend/src/Service/BusinessService.php` | Dashboard/KPI/report/risk/decision/import/admin query facade | BusinessRepository | summary/intelligence/admin routes | broad business tables | dashboards/reports/risk/decisions/admin | dashboard/analytics/domain services | IN PROGRESS | partial summaries |
| `backend/src/Service/DataWorkspaceService.php` | Upload validation, extraction metadata, import lifecycle, integration sync | repositories, filesystem, config, outbox | documents/import/integration routes | documents, imports, integrations, sync runs, outbox | document/import/integration screens | object storage/workspace/import/sync services | NOT STARTED | no Spring tests |
| `backend/src/Service/EnterpriseWorkflowService.php` | Invoice, customer, supplier, PO business rules and transaction orchestration | EnterpriseWorkflowRepository | finance/procurement routes | invoice*, customer, supplier, PO, stock | finance/operations | finance/procurement application services | NOT STARTED | no Spring tests |
| `backend/src/Service/LedgerService.php` | Sale/expense/stock/report transaction behavior | LedgerRepository | finance/operations/report routes | sales, items, stock, expenses | finance/operations/reports | finance/inventory application services | IN PROGRESS | partial H2 tests |
| `backend/src/Service/OutboxDispatcher.php` | Retry/failure scheduling and outbox dispatch | OutboxRepository, Logger | CLI/background worker | outbox_events, event_notifications | admin/outbox | scheduled dispatcher/outbox service | NOT STARTED | no worker test |
| `backend/src/Service/PasswordResetDelivery.php` | Password-reset delivery contract | delivery implementation | forgot-password | password_reset_tokens | reset UI | mail delivery/notification adapter | BLOCKED | no provider sink |
| `backend/src/Service/PhpMailPasswordResetDelivery.php` | PHP mail delivery implementation | PHP mail/config | forgot-password | password_reset_tokens | reset UI | email provider adapter | BLOCKED | no delivery provider |
| `bin/backfill-document-hashes.php` | Backfill document content fingerprints | PDO, document files | CLI utility | documents | document vault | migration job/admin task | NOT STARTED | no idempotency test |
| `bin/cpanel-preflight.php` | Hosting preflight/configuration checks | PHP, cPanel environment | deployment/tooling | none | none | deployment startup probe/health check | NOT STARTED | no deployment probe |
| `bin/create-platform-admin.php` | Create platform-level administrator | PDO, password hashing | CLI utility | users, organisations, roles | none | admin bootstrap command | NOT STARTED | no test |
| `bin/migrate.php` | Execute PHP database migrations | migration classes/PDO | CLI migration | schema_migrations + all | none | Flyway | TESTED | Flyway V1 applied to test branch |
| `bin/process-outbox.php` | Process pending outbox events | OutboxDispatcher/Logger | background job | outbox_events, event_notifications | admin/outbox | scheduled Spring worker | NOT STARTED | no worker test |
| `bin/replay-outbox.php` | Replay failed/dlq outbox events | OutboxRepository | admin/CLI utility | outbox_events | administration | replay service/admin API | IN PROGRESS | replay route partial |
| `bin/seed-demo-user.php` | Seed demo/controlled user | PDO/password hashing | CLI/test utility | users, organisations, roles | demo login | test profile/fixture seeder | BLOCKED | no release fixture policy |
| `bin/sync-integrations.php` | Run external integration synchronization | DataWorkspace/Outbox | CLI/background | integrations, sync runs, outbox | integrations | integration scheduler/adapters | NOT STARTED | no connector tests |
| `database/migrations/001_authentication.php` | Authentication schema: organisations/users/roles/permissions/reset/login | PDO | database migration | auth tables | auth/admin | Flyway V1 | TESTED | schema validation partial |
| `database/migrations/002_login_attempt_retention.php` | Login-attempt retention/cleanup schema | PDO | database migration | login_attempts | login | Flyway migration/job | TESTED | static schema validation |
| `database/migrations/003_business_domains.php` | Core finance/operations/schema | PDO | database migration | products, customers, suppliers, sales, expenses, stock | finance/operations | Flyway V1/domain migrations | TESTED | static schema validation |
| `database/migrations/004_business_permissions.php` | Business-domain permission seed | PDO | database migration | roles, permissions, role_permissions | auth/admin | role/permission seed migration | TESTED | static schema validation |
| `database/migrations/005_sale_cost_snapshot.php` | Sale-time cost snapshot schema | PDO | database migration | sale_items, sales | finance/operations | sale entity/migration | TESTED | static schema validation |
| `database/migrations/006_invoice_sales_link.php` | Link invoices to sales | PDO | database migration | invoices, sales | finance | invoice/sale migration | NOT STARTED | no behavioral test |
| `database/migrations/007_invoice_credits.php` | Invoice credit/refund/payment schema | PDO | database migration | invoice*, payments | finance | finance migrations/entities/services | NOT STARTED | no ledger reconciliation |
| `database/seed_demo_apex.php` | Demo tenant data seeding | PDO | CLI/test seed | many business tables | demo dashboards | test-only seed profile | BLOCKED | no synthetic reconciliation |
| `tests/business.php` | Business repository/workflow assertions | PHP PDO/test harness | PHP test suite | business tables | none | JUnit business tests | TESTED | passed in existing audit |
| `tests/data_workspaces.php` | Import/document/integration workspace assertions | PHP test harness | PHP test suite | import/document/integration tables | document/import/integration | JUnit/workflow integration tests | TESTED | 21 assertions reported |
| `tests/lint.php` | PHP syntax lint runner | PHP CLI | test tooling | none | none | Maven/checkstyle/build lint | TESTED | passed historically |
| `tests/mysql_integration.php` | Live MariaDB integration test that writes/deletes data | PDO, MariaDB | PHP integration suite | many business tables | none | PostgreSQL Testcontainers/JDBC integration | BLOCKED | not run by audit due writes |
| `tests/outbox.php` | Outbox enqueue/dispatch assertions | PHP test harness | PHP test suite | outbox_events, event_notifications | admin/outbox | Spring integration/outbox tests | TESTED | 16 assertions reported |
| `tests/run.php` | Aggregate PHP suite runner | PHP test files | test runner | suite-dependent | none | Maven test runner | TESTED | 32 passed reported |
| `tests/workflows.php` | Workflow assertions | PHP test harness | PHP test suite | finance/operations/procurement | finance/operations | JUnit workflow integration tests | TESTED | 10 passed reported |

## PHP Migration Waves

1. **P0 identity, session, tenant and account state:** Auth, session, account, CSRF, permissions, login throttling, password reset delivery.
2. **P0 audit and outbox:** append-only audit, replay, monitoring and persistent event delivery.
3. **P1 finance and inventory:** sales, refunds, expenses, customers, invoices, credits, payments, stock concurrency and procurement.
4. **P2 reporting and analytics:** reports, financial reconciliation, forecast, risk, decisions and data imports.
5. **P3 documents and integrations:** uploads, object storage, import jobs, connectors and synchronization.
6. **P4 deployment and retirement:** frontend cutover, PHP disablement, archive and removal.

## Immediate Blockers

- No authoritative complete MariaDB export or live source-connection evidence.
- No approved real Neon credentials or integration environment for the migration run.
- Password-reset delivery provider is not configured.
- Spring stock updates are not concurrency-safe.
- Spring business requests do not uniformly revalidate account, session, organisation, and tenant state.
- PHP CLI, Docker, Playwright, and live browser E2E are unavailable in the current environment.
