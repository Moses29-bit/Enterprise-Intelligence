# VANTIQ — Project Completion Roadmap

**Assessment date:** 2026-12-03  
**Planning basis:** Preserve current PHP behavior as the reference while the backend-of-record decision is made. Do not perform production migration or broad refactoring before approval. Estimates are rough person-weeks; source-data recovery and vendor/owner wait time are excluded.

## Roadmap overview

| Phase | Goal | Priority | Estimate |
|---|---|---|---:|
| 1. Critical defects and security | Contain data exposure and close identity, reset, concurrency, and money-integrity risks | P0 | 2–4 weeks |
| 2. Database and migration completion | Establish the source of truth and prove full, recoverable migration | P0 | 4–8 weeks after source access |
| 3. Backend and API completion | Select target backend and establish verified behavioral parity | P1 | 5–10 weeks |
| 4. Business workflow completion | Complete finance, inventory, imports, and administration lifecycle | P1 | 5–10 weeks |
| 5. Frontend and UX refinement | Validate real browser journeys, accessibility, and measured performance | P1 | 2–4 weeks |
| 6. Intelligence and analytics | Turn schemas/summary surfaces into evaluated, explainable capabilities | P2 | 4–8 weeks |
| 7. Integration and automation | Deliver actual connector sync, durable event workers, and safe document/notification operations | P2 | 5–10 weeks, connector-dependent |
| 8. Testing and quality assurance | Add release CI and complete API, database, security, and browser coverage | P0/P1 | 3–6 weeks |
| 9. Deployment and production readiness | Prove operational safeguards, restore, monitoring, onboarding, and commercial processes | P0 | 3–6 weeks |

**Indicative total:** approximately **33–66 engineer-weeks**, with work that can proceed in parallel. For a small team of two to three engineers plus part-time QA/operations, plan roughly **6–12 calendar months** to a commercially supportable release, excluding unresolved source recovery, integration-provider onboarding, and compliance/legal requirements. A narrower PHP-only commercial MVP could be smaller, but requires an explicit scope and should not be described as Spring migration completion.

## Phase 1 — Critical defects and security

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P1.1 | Confirm backend of record, cutover constraints, and product MVP scope; prevents incompatible parallel implementations. | Product decision; `backend/src/`, `backend/spring/`, frontend API client | Owner/architect decision | P0 / 2–4 days | Signed decision names supported backend, sunset policy, required flows, and data owner. |
| P1.2 | Enforce account/session-version/organization-state checks on every protected Spring request; prevent revoked/disabled identities retaining access. | Spring auth and tenant guards/controllers | P1.1 | P0 / 3–5 days | Unit/API tests deny inactive user, stale session, removed membership, and inactive organization for every protected route. |
| P1.3 | Implement password-reset delivery and lifecycle; remove success-shaped response without delivery. | Spring `AuthService`, auth controller, mail configuration | Delivery-provider decision; P1.1 | P0 / 3–5 days | Non-enumerating response; single-use expiring token; rate limits; success/failure delivery tests. |
| P1.4 | Make Spring stock decrement atomic and transactional; prevent overselling. | `TenantScopedApiController`, PostgreSQL integration tests | Test DB | P0 / 2–4 days | Concurrent requests against limited stock never produce negative stock or excess sales. |
| P1.5 | Replace PHP monetary floats with exact arithmetic and define rounding policy. | `EnterpriseWorkflowRepository.php`, `LedgerRepository.php`, `BusinessRepository.php` | Finance policy | P0 / 1–2 weeks | Boundary, tax, multi-line, payment, credit/refund, and valuation tests reconcile exactly to stored decimals. |
| P1.6 | Harden database access and test-branch data classification. | Neon project/branch policy, runtime configuration and secret process | Database owner | P0 / 1–3 days | Approved network restrictions, protected branches, least-privilege access, and written test-data classification verified. |

## Phase 2 — Database and migration completion

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P2.1 | Recover and inventory the 13-table dump and claimed 51-table source artifacts; establish authoritative source. | External data exports; `database/`; `docs/migration/` | Data-owner access, P1.1 | P0 / 1–3 weeks, availability-dependent | Dated/checksummed sources, schema/table/row inventory, and approved source-of-truth record explain the discrepancy. |
| P2.2 | Compare every authoritative source table/column and migration against MariaDB baseline and Flyway V1. | `database/vantiq_schema.sql`, migrations 001–012, Spring V1 | P2.1 | P0 / 1–2 weeks | Mapping includes transformations/omissions/constraints and is reviewed; no table-count-only sign-off. |
| P2.3 | Define and test collation, email normalization, timestamps, decimal, sequences, and nullability rules. | Migration utility, Flyway schema, auth/import code | P2.1–P2.2 | P0 / 3–5 days | Disposable fixture set covers duplicate identities, time zones, decimal limits, and key continuity. |
| P2.4 | Run full disposable migration rehearsal with reconciliation and recovery. | `VantiqDataMigrator`, both database schemas, test harness | P2.1–P2.3 | P0 / 1–2 weeks | All rows/keys/critical totals/counts/hashes reconcile; restart/resume, failure, rollback, and restore are evidenced; business owner signs. |

## Phase 3 — Backend and API completion

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P3.1 | Publish an executable route/behavior contract for all 73 PHP surfaces and map each to retain/port/retire. | `Application.php`, Spring controllers, API documentation | P1.1 | P1 / 1 week | Every method/path has schema, permission, tenant, error, transaction, side-effect, and disposition. |
| P3.2 | Port only approved missing endpoint families or formally retain PHP as supported backend; prioritize finance, procurement, imports, documents, and admin. | Spring controllers/services/repositories and frontend API | P3.1, P2.2 | P1 / 3–7 weeks | Required workflows pass the same synthetic contract tests on the target backend; no unapproved route silently disappears. |
| P3.3 | Align API errors, validation, audit, transaction boundaries, permissions, and OpenAPI/versioning. | PHP/Spring APIs and generated contract | P3.1 | P1 / 1–2 weeks | Contract tests verify consistent status/error formats and access-denial behavior; docs generated/checked in CI. |
| P3.4 | Implement consistent SSE cursor/reconnect/replay behavior. | PHP event stream, Spring `EventOutboxController` | P3.1 | P1 / 1–2 weeks | Automated tests verify reconnect, last-event cursor, permission checks, duplicates, and bounded resource use. |

## Phase 4 — Business workflow completion

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P4.1 | Define and implement operational general ledger, balanced postings, close, and reconciliation. | Finance repositories/services, ledger migrations, finance UI | Finance owner; P1.5 | P1 / 3–6 weeks | Every approved sale/invoice/payment/credit/expense produces balanced journals; trial balance and reconciliation tests pass. |
| P4.2 | Complete product/customer/supplier and branch workflow lifecycles, including edit/archive/approval rules. | API routes, repositories, frontend business modules | P1.1, P3.1 | P1 / 1–3 weeks | Role-protected CRUD/state transitions are audit-recorded and tested. |
| P4.3 | Decide whether imports are reporting-only or operational and enforce downstream side effects. | `DataWorkspaceService`, import repository, stock/finance workflows | P4.1, P3.1 | P1 / 1–2 weeks | Import contract specifies items, inventory, accounting, deduplication, rollback, and tests match native workflow or explicitly exclude it. |
| P4.4 | Complete procurement-to-receipt-to-stock-to-accounting behavior. | Purchase orders, supplier, inventory, ledger | P4.1, P4.2 | P1 / 1–3 weeks | End-to-end synthetic purchase, partial receipt, cancellation/return, and accounting tests reconcile. |

## Phase 5 — Frontend and user experience

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P5.1 | Verify all screens against the selected API and remove unavailable/placeholder report choices. | `frontend/src/views/`, API services | P3.1–P3.3 | P1 / 3–5 days | Every visible action has a working API contract or a clear unavailable state; role restrictions match server behavior. |
| P5.2 | Add browser journeys for onboarding, authentication, finance, inventory, imports, documents, and access denial. | Frontend and API test harness | P3.2–P4.4 | P1 / 1–2 weeks | Automated browser tests pass on supported desktop/mobile viewports with explicit loading/error/empty states. |
| P5.3 | Measure and improve accessibility/responsiveness/performance; reduce icon font and analytics payload. | Frontend assets/components/CSS | Browser harness | P1 / 3–7 days | Accessibility checks and keyboard flows pass; agreed bundle/first-load budgets and measured performance targets are met. |

## Phase 6 — Intelligence and analytics capabilities

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P6.1 | Define KPI, report, data freshness, and source lineage semantics. | Reports/dashboard services and product documentation | P4.1, P2.4 | P2 / 1–2 weeks | Each KPI has owner, formula, source, refresh SLA, permissions, and reconciliation examples. |
| P6.2 | Implement evaluated forecast and anomaly/risk generation only for approved use cases. | Forecast/risk schemas, services, scheduled jobs, UI | P6.1, reliable history | P2 / 2–5 weeks | Baselines, back-testing, quality thresholds, explainability, monitoring, and human override are tested; outputs clearly labeled. |
| P6.3 | Complete scenario comparison, sensitivity, approval, and outcome tracking. | Decision scenario service/UI | P1.5, P6.1 | P2 / 1–2 weeks | Scenario results are reproducible, auditable, exact-decimal, and compared against actual outcomes. |

## Phase 7 — Integration and automation

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P7.1 | Select and implement the first real connector with secure auth and idempotent incremental sync. | `DataWorkspaceService`, connector workers, credentials | Named vendor access; P3.1 | P2 / 3–6 weeks per connector | Vendor sandbox contract tests cover paging, retries, conflicts, secrets, dedupe, and reconciliation. |
| P7.2 | Deploy reliable outbox workers, scheduling, retry/dead-letter and operator recovery. | PHP/Spring outbox, deployment scheduler, monitoring | P3.4, P9.1 | P2 / 1–2 weeks | Restart/retry/replay tests prove no lost or duplicate business effects; worker health/lag alerts work. |
| P7.3 | Complete notification and document lifecycle security. | Upload/storage, notification delivery, retention | P1.6 | P2 / 1–2 weeks | Authorization, malware/size limits, retention/deletion, delivery status, and failure handling pass controlled tests. |

## Phase 8 — Testing and quality assurance

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P8.1 | Make PHP, Spring, TypeScript, migration checks, and dependency checks required CI gates. | `.github/workflows/`, build scripts | P1.1 | P0 / 1–2 weeks | Clean PR CI runs all checks; failures block merge; no production credentials needed for standard tests. |
| P8.2 | Add disposable MariaDB/PostgreSQL integration and full migration verification. | Test fixtures, migration runner, test infrastructure | P2.4 | P0 / 1–2 weeks | Reproducible fresh database and migration tests with counts/hashes/financial invariants. |
| P8.3 | Add browser, API permission/tenant, and security regression suites. | Frontend tests, API tests, security config | P5.2, P1.2 | P0 / 1–2 weeks | Critical user journeys, cross-tenant denial, CSRF/session expiry, upload validation, and role matrix pass in CI/staging. |
| P8.4 | Establish performance, restore, and release sign-off evidence. | Staging environment, backup/monitoring | P9.1 | P0 / 1–2 weeks | Agreed load/SLO targets pass; restore drill meets RPO/RTO; QA/security/business owners sign. |

## Phase 9 — Deployment and production readiness

| ID | Task / why | Affected areas | Dependencies | Priority / effort | Acceptance and verification |
|---|---|---|---|---|---|
| P9.1 | Document and implement production deployment, secrets, restricted networking, TLS, migration, and rollback. | Deployment configuration, Neon, CI/CD | P1.6, P2.4, P8.1 | P0 / 1–2 weeks | Staging deployment is repeatable, least-privilege, monitored, and has tested rollback/restore instructions. |
| P9.2 | Establish backups, restore drills, observability, SLOs, alert ownership, and incident runbooks. | Database/platform monitoring and operations docs | Hosting/business requirements | P0 / 1–2 weeks | Restore meets approved RPO/RTO; alert and incident exercises are recorded. |
| P9.3 | Complete commercial onboarding, subscription/licensing, support, and data-handling documentation. | Product/admin, billing integration or process, customer docs | Product/legal decisions | P1 / 1–3 weeks | A new organization can onboard, administer users, understand plans/data handling, and contact support; legal/commercial owners approve. |
| P9.4 | Run gated cutover rehearsal and obtain explicit approval before production migration. | All services and data owners | P2.4, P3–P8, P9.1–P9.3 | P0 / 3–5 days plus owner wait | Signed migration reconciliation, restore evidence, security/QA sign-off, rollback plan, and business go/no-go. No cutover before approval. |

## Critical path and parallel work

**Critical path:** backend-of-record/scope decision (P1.1) → authoritative source recovery (P2.1) → schema/data reconciliation and rehearsal (P2.2–P2.4) → required API/workflow parity (P3/P4) → browser and security acceptance (P5/P8) → deployment/restore evidence (P9) → explicit cutover approval (P9.4).

**Can proceed in parallel after initial ownership decisions:** Spring session/reset hardening and PHP exact-money work; CI scaffolding; historical-document reconciliation; frontend performance/accessibility measurement; BI KPI definitions; production networking/branch-protection review. Do not parallelize destructive migration work or use the inherited test branch as an assumed sanitized dataset.

## Initial commercial release versus enhancements

**Essential before a commercial enterprise release:** secure tenant/account/session controls; authoritative and recoverable data migration; core finance/inventory correctness; documented API behavior; complete onboarding and user administration; auditable workflows; backups/restore, monitoring, support and incident processes; CI and browser acceptance; clear subscription/licensing and data-handling terms.

**Can follow a controlled initial release if not marketed as present:** advanced predictive forecasting, automated anomaly detection, broad connector catalog, sophisticated scenario optimization, and multi-warehouse/lot-level inventory. Any feature shown in the UI or sold as a capability must have an explicit supported/limited label and verified behavior.

## Completion exit criteria

VANTIQ is ready for commercial deployment only when the critical path is complete, the data owner signs source/target reconciliation, required workflows pass end-to-end tests, security findings are retested, recovery objectives are proven, and support/commercial processes are operational. A schema migration or green frontend build alone is not a release criterion.
