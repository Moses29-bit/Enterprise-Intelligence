# VANTIQ — API Compatibility Report

**Assessment date:** 2026-12-03  
**Comparison:** Current PHP route registry versus Spring Boot controller mappings. This is a source inventory, not a runtime contract test.

## Summary

- **PHP:** 71 routes registered by `backend/src/Application.php`, plus `/health` and `/events/stream` = **73 API surfaces** at this audit snapshot.
- **Spring:** **32 mapped method/path operations** were identified across health, auth, tenant-scoped business, and event/outbox controllers.
- The 32 Spring method/path shapes correspond to existing PHP surfaces, giving approximately **43.8% shape coverage** (32/73). This is only a directional route-shape comparison. It is **not** evidence of behavioral compatibility.
- Spring has no complete coverage for invoice/payment/credit workflows, data workspaces/imports, documents, reports/analytics, suppliers/purchase orders, and several administration/integration flows present in PHP.
- No single executable, versioned OpenAPI contract that proves backend parity was identified.

## Spring route coverage by group

| Group | Mapped operations | Compatibility observations |
|---|---:|---|
| Health | 1 | Health response shape and deployment readiness semantics need contract tests. |
| Authentication | 10 | Includes CSRF, register/login/logout/current user, password change/reset, account status, and roles. Reset delivery is not wired; account/session lifecycle checks differ from PHP. |
| Finance and operations | 18 | Includes finance/operations summaries, products, inventory movement, sales/refund, expenses, admin overview, users, branches, departments, roles, and audit. This is a narrow business slice, not full module parity. |
| Events/outbox | 3 | Includes failures, replay, and stream operations. Spring SSE currently sends a batch and completes, unlike the PHP stream's bounded cursor behavior. |
| **Total** | **32** | Route names and methods alone do not prove matching validation, permissions, transactions, error responses, side effects, or event semantics. |

## Capability comparison

| Domain | PHP implementation | Spring implementation | Compatibility status / gap |
|---|---|---|---|
| Authentication | Cookie session, CSRF, account and permission enforcement | Login/register/session/reset and role endpoints | **Partial.** Business calls do not uniformly re-check account status, session version, and organization status; reset request lacks delivery implementation. |
| Organization/tenant | Tenant-scoped repositories and organization workflows | Tenant guard and partial admin routes | **Partial.** Route coverage is limited; lifecycle/session invalidation and full membership behavior differ. |
| Finance | Sales, invoices/items, payments, credits/refunds, expenses, summary/report paths | Summaries, sales/refund, expenses | **Low parity.** Invoices, payment lifecycle, credits, detailed financial reports, reconciliation, and ledger posting are not represented in the route set. |
| Inventory/procurement | Products, movements, stock-linked sales, suppliers, purchase orders/receipts | Product list/create, movement create, sales | **Partial.** Procurement is absent; sale stock update lacks PHP's conditional concurrency protection. |
| Business intelligence | Financial summary/reporting, import, forecasts/risk/scenario paths | Summary endpoints only in the inspected route set | **Low parity.** No equivalent imports, document/data workspace, report catalog, forecasting generation, risk detection, or scenario lifecycle. |
| Documents/imports | Upload/extraction, import validation/commit/rollback, workspace management | No equivalent mapped workflows identified | **Missing in Spring route set.** |
| Integrations | Connector checks/configuration and sync-related records | No equivalent full connector lifecycle identified | **Missing / not verified.** |
| Events | PHP outbox worker, bounded SSE/cursor/replay behavior | Outbox actions and one-batch SSE completion | **Partial / behavior differs.** |

## Known behavioral incompatibilities

1. **Password reset:** Spring can store a hashed random token but does not demonstrate sending it; the response can imply successful delivery. PHP behavior includes its own configured delivery/failure semantics.
2. **Session/account state:** PHP middleware checks active account/session/organization state on protected requests. Spring business controllers do not uniformly repeat these checks.
3. **Concurrent inventory:** PHP's stock update conditionally enforces sufficient stock in the transaction; Spring checks and decrements separately, allowing a race.
4. **SSE:** PHP supports cursor/bounded stream behavior; Spring emits a batch and completes. Reconnection and cursor semantics are not interchangeable.
5. **Financial behavior:** PHP already contains invoice/payment/credit workflows but uses floating-point calculations; Spring does not expose equivalent workflows. A route match on summary/sale does not imply the same calculations or side effects.
6. **Imports and downstream effects:** PHP import writes are distinct from native transaction flows. Side effects need an explicit contract before porting or comparing results.

## Required parity process

1. Approve the target backend and identify the PHP routes that remain supported versus those to be retired.
2. Generate a method/path inventory from both codebases and map every route to a business capability, permission, request/response schema, error contract, transaction boundary, and side effect.
3. Build executable contract tests against PHP as the behavioral reference using synthetic fixtures; do not use production data.
4. Add Spring implementations only for approved requirements, including behavioral edge cases; test both backends with the same cases.
5. Add explicit API versioning/deprecation and frontend migration tests. Do not switch frontend base URLs until all critical flows pass.

## Acceptance criteria

- Every required PHP route has an approved target mapping or documented retirement.
- Request/response, authorization, tenant scope, transaction semantics, and emitted events are verified—not just endpoint names.
- Finance, inventory, imports, and session lifecycle pass the same synthetic workflow suite against the target implementation.
- SSE cursor/reconnect behavior and error handling are contract-tested.
- Frontend browser flows pass against the selected backend before cutover.

Related issues: VTIQ-02, VTIQ-03, VTIQ-04, VTIQ-06, VTIQ-12, VTIQ-13, and VTIQ-15 in the [technical debt register](VANTIQ_TECHNICAL_DEBT_REGISTER.md).
