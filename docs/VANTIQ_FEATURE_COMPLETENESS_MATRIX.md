# VANTIQ — Feature Completeness Matrix

**Assessment date:** 2026-12-03  
**Evidence standard:** “Implemented” means relevant source exists; “verified” additionally requires a successful test or observed workflow. A build or screen that displays data is not treated as an end-to-end business workflow.

**Status terms:** **Implemented / locally tested** = source and a focused local test exist; **Partial** = a slice exists but material behavior is missing or unverified; **Missing** = no corresponding implementation was found; **Not verified** = repository/service evidence is insufficient to determine runtime behavior.

## Organization and administration

| Capability | Status | What exists / what works | Gaps and verification |
|---|---|---|---|
| Organization/workspace onboarding | Partial | PHP registration creates an organization and initial account; Spring has registration routes. | No verified production onboarding, self-service organization settings, plan selection, or end-to-end browser flow. |
| Multi-tenancy | Implemented / locally tested in PHP | Organization-scoped repository queries, tenant-aware authorization, and tenant-scoped schema relationships exist; focused PHP and Spring guard tests pass. | No live cross-tenant penetration test. Spring business endpoints do not uniformly re-check current account/session/organization state. |
| Branches and departments | Partial | PHP and Spring expose list/create operations; records are tenant-scoped. | Edit/archive lifecycle, branch-specific permissions, and complete operational use of branch scope are not demonstrated. |
| User lifecycle | Partial | Login, registration, account status, roles, and user listing exist. | Invitation, onboarding recovery, complete deactivation/revocation behavior, and delegated administrator UX are incomplete or unverified. |
| Roles and permissions | Partial | PHP permission middleware and role checks exist; Spring has role and tenant guards. | Custom role/permission administration and full endpoint-by-endpoint parity are not established. |
| Organization settings | Missing / partial | Basic organization metadata is present. | No complete settings API/UI lifecycle was found. |
| Audit trails | Partial | Audit records and audit-list surfaces exist. | Retention, tamper resistance, administrator activity coverage, and production log/alert integration are unverified. |

## Finance

| Capability | Status | What exists / what works | Gaps and verification |
|---|---|---|---|
| Chart of accounts / general ledger | Missing as an operational workflow | MariaDB migration 008 and PostgreSQL schema define `ledger_accounts` and `ledger_entries`. | No application references to those tables were found in `backend/src`; no posting engine, journal lifecycle, trial balance, or ledger reconciliation was demonstrated. |
| Sales | Implemented in PHP / partial in Spring | PHP sales flow updates inventory transactionally and has workflow tests. Spring exposes list/create/refund routes. | Spring stock decrement is not conditionally protected against concurrent sales; cross-backend parity and live DB behavior are unverified. |
| Invoices and invoice items | Implemented in PHP / not present in Spring route set | PHP supports invoice creation and itemized totals. | Monetary calculations use PHP `float`; no production financial accuracy or complete tax rules were verified. |
| Payments and partial payments | Implemented in PHP / not present in Spring route set | PHP has payment records, balances, and partial-payment calculations. | No payment-provider integration, settlement reconciliation, or live financial integration test. |
| Credit notes and refunds | Implemented in PHP / partial in Spring | PHP supports credits/refunds; Spring exposes a sale-refund route. | Refund/credit accounting and stock consequences are not demonstrated as double-entry postings; parity is incomplete. |
| Accounts receivable | Partial | Invoice balances and payment totals are calculated. | Collections workflow, aging, write-offs, and reconciliation to a ledger are not demonstrated. |
| Income, expenses, financial reporting | Partial | PHP records expenses and exposes summary/financial reporting. | Report registry advertises revenue, expense, inventory, risk, forecast, and decision reports; the API surface is narrower (notably `/reports/financial`). No verified reconciliation or export parity. |
| Financial reconciliation | Missing | No bank-feed or statement-matching workflow found. | Reconciliation, journal controls, period close, and exception handling need design and implementation. |

## Inventory and operations

| Capability | Status | What exists / what works | Gaps and verification |
|---|---|---|---|
| Product management and categories | Partial | Product listing/creation and category fields exist. | Full product edit/archive and category lifecycle endpoints are not demonstrated. |
| Stock levels and movements | Implemented in PHP / partial in Spring | PHP records adjustments/movements; sales and receiving flows update stock. | No demonstrated multi-warehouse/bin/lot/serial model. Spring concurrency safety needs correction and tests. |
| Stock adjustments | Implemented / locally tested | Movement/adjustment paths and tests exist. | Approval controls, reason codes, and reconciliation between physical counts and book stock need fuller coverage. |
| Suppliers and purchase orders | Partial | PHP supplier and purchase-order/receiving workflows exist. | Full supplier CRUD, approvals, cancellation/returns, and end-to-end procurement verification are missing or unverified. |
| Inventory valuation | Partial | Weighted-average cost calculations and unit-cost snapshots exist in PHP. | Floating-point arithmetic and no verified accounting postings weaken financial integrity; valuation is not independently reconciled. |
| Sales operations | Implemented in PHP / partial in Spring | A PHP sale can be connected to stock changes; targeted workflow tests pass. | Imported sales can be created as summary records without the same item/stock workflow; consistency and idempotency need explicit rules. |

## Intelligence, analytics, and decisions

| Capability | Status | What exists / what works | Gaps and verification |
|---|---|---|---|
| Dashboards and KPIs | Partial | Frontend dashboards call API summary endpoints; data is not merely hard-coded placeholder content. | Browser rendering, freshness, KPI definitions, permissions, and performance are unverified. |
| Financial/operational reports | Partial | PHP provides summary and financial report data. | Some advertised report types do not have matching complete endpoints; no scheduled report/export validation. |
| Data imports and validation | Implemented / locally tested | CSV/XLSX processing, validation, commit/rollback mechanics, and data-workspace tests exist. | Imported records may not trigger equivalent downstream sale/inventory/ledger behavior; live database, large-file, and adversarial-file tests were not run. |
| Forecasting | Partial | Forecast and forecast-result schema/read paths exist; seed data can populate results. | No production forecasting generation pipeline, model evaluation, confidence interval, or scheduled refresh was found. |
| Predictive analytics / anomaly detection | Missing | No validated prediction/anomaly generation pipeline was identified. | Needs data-quality criteria, model baseline, evaluation, monitoring, and user-visible explanations before being marketed. |
| Risk monitoring | Partial | Risk records and review/status surfaces exist. | Automated detection/rule generation and alert delivery were not demonstrated. |
| Decision scenarios | Partial | PHP can create and calculate a scenario from assumptions; focused workflow tests exist. | Scenario comparison, approval, sensitivity analysis, persisted outcome tracking, and robust financial arithmetic are incomplete. |
| Intelligence insights | Partial / not verified | Supporting schema and summary structures exist. | No demonstrated end-to-end insight generation and provenance workflow. |

## Documents, integrations, and events

| Capability | Status | What exists / what works | Gaps and verification |
|---|---|---|---|
| Document upload and extraction | Partial | PHP data workspace validates/stores files and supports extraction paths. | Malware scanning, retention/hold policy, download/delete authorization lifecycle, and real document-provider behavior are not verified. |
| Notifications | Partial | Event/outbox infrastructure exists. | Email/SMS delivery configuration and delivery outcomes are not evidenced end-to-end. |
| Outbox/event processing | Implemented / locally tested in PHP | Outbox storage, processing code, and 16 assertions in the focused outbox suite exist. | A reliable deployed worker/scheduler, dead-letter/replay operations, and delivery monitoring are not established. |
| Server-sent events | Partial | PHP has a bounded stream and event cursor behavior. Spring stream sends a batch and completes. | Spring is not behaviorally equivalent; reconnect, cursor, permissions, and long-lived delivery need contract tests. |
| External integrations | Partial | Connector configuration/checks and encrypted credential handling exist. | No verified business-data synchronization with external ERP/accounting systems; connector checks are not equivalent to a production integration. |
| Synchronization history | Partial | Run/status fields and event history structures exist. | Idempotent incremental sync, conflict handling, retries, and operator recovery are not verified. |

## Frontend and quality

| Capability | Status | What exists / what works | Gaps and verification |
|---|---|---|---|
| Navigation and screen organization | Implemented / build verified | React modules and route/navigation structure exist. | Usability and navigation behavior were not exercised in a browser during this audit. |
| API integration and authentication | Implemented / typecheck verified | Central API client uses credentialed requests and CSRF handling for the PHP contract. | Browser login/logout/expiry/permission flows and Spring compatibility were not tested. |
| Forms, validation, loading/error/empty states | Partial | Reusable form/API patterns and state handling exist across views. | Per-screen accessibility and validation behavior require browser testing; cannot infer consistency from a successful build. |
| Responsiveness and accessibility | Not verified | Responsive styling and semantic/label patterns exist in source. | No WCAG audit, keyboard-only run, screen-reader test, or cross-device browser pass was run. |
| Performance | Partial | Lazy-loaded routes/chunks are present and production build succeeds. | Build emitted an approximately 5.4 MB Material Symbols font and a large analytics chunk; no browser timing or Core Web Vitals data exists. |
| Automated quality | Partial | PHP focused suites/lint, Spring tests, frontend typecheck/build passed. | No verified browser E2E, live source DB integration, full migration validation, or complete CI gate. |

## Completion conclusion

The PHP implementation has real, tested slices of several business workflows; it should not be described as “UI only.” Conversely, a screen, route name, seed record, or schema table does not prove that the corresponding end-to-end workflow is complete. Commercial release requires the database/source-of-truth, security, accounting, migration, operational, and browser-acceptance gaps documented in the [technical debt register](VANTIQ_TECHNICAL_DEBT_REGISTER.md) and [roadmap](VANTIQ_PROJECT_COMPLETION_ROADMAP.md).
