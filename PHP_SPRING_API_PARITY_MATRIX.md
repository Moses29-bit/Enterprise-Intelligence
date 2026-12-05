# VANTIQ PHP/Spring API Parity Matrix

**Assessment date:** 2026-12-05
**PHP authority:** `backend/src/Application.php`, PHP controllers, and existing compatibility audits.
**Spring evidence:** Spring MVC source and focused H2 tests.
**Status rule:** Route shape alone is not parity. Behavior is only marked beyond NOT STARTED when source and tests demonstrate the contract.

## Summary

| Metric | Count |
|---|---:|
| PHP router routes | 71 |
| PHP health/SSE surfaces | 2 |
| PHP total API surfaces | 73 |
| Spring mapped operations | 32 |
| Spring routes with matching PHP route shape | 32 |
| PHP routes with verified behavior parity | 0 |

Spring implementation status for the 32 matching routes is partial or unverified. No route is marked VERIFIED.

## API Matrix

| Method | PHP endpoint | Spring mapping | Request/response contract | Tenant/auth behavior | Tests | Frontend verified | Status |
|---|---|---|---|---|---|---|---|
| GET | `/api/health` | `/api/health` | `{success,data,error}`; `java_version`, database connected | public/liveness | health test | type/build only | TESTED |
| GET | `/api/auth/csrf` | `/api/auth/csrf` | `data.csrfToken` | session/CSRF | auth test foundation | type/build only | IMPLEMENTED |
| POST | `/api/auth/register` | `/api/auth/register` | organisation_name/name/email/password; user+CSRF | owner provisioning transaction | auth parity test | no browser E2E | TESTED |
| POST | `/api/auth/login` | `/api/auth/login` | email/password; user+CSRF | throttle, account/org/session checks | auth parity test | no browser E2E | TESTED |
| POST | `/api/auth/logout` | `/api/auth/logout` | loggedOut/CSRF lifecycle | invalidate session | auth test foundation | no browser E2E | IMPLEMENTED |
| GET | `/api/auth/me` | `/api/auth/me` | current user/org/roles/permissions | account and session-version check | auth parity test | no browser E2E | TESTED |
| POST | `/api/auth/change-password` | `/api/auth/change-password` | snake_case password fields; changed+CSRF | current password/session revocation | auth test foundation | no browser E2E | IMPLEMENTED |
| POST | `/api/auth/forgot-password` | `/api/auth/forgot-password` | anti-enumeration message | reset token stored | auth test foundation | no browser E2E | BLOCKED |
| POST | `/api/auth/reset-password` | `/api/auth/reset-password` | token/password; reset+CSRF | expiry/single use | auth test foundation | no browser E2E | IMPLEMENTED |
| PATCH | `/api/auth/accounts/{id}/status` | `/api/auth/accounts/{id}/status` | status; account result | tenant/permission/last-owner | auth parity test | no browser E2E | TESTED |
| PUT | `/api/auth/accounts/{id}/roles` | `/api/auth/accounts/{id}/roles` | role_ids; assignment | tenant/permission/last-owner | auth parity test | no browser E2E | TESTED |
| GET/PATCH | `/api/admin/organisation` | `/api/admin/organisation` | organisation read/update | tenant + `users.manage` | auth parity test | no browser E2E | TESTED |
| GET | `/api/admin/permissions` | `/api/admin/permissions` | permission list | tenant + `users.manage` | auth parity test | no browser E2E | TESTED |
| POST | `/api/admin/roles` | `/api/admin/roles` | role name/description/permission IDs | tenant + `users.manage` | no dedicated test | no browser E2E | IMPLEMENTED |
| PUT | `/api/admin/roles/{id}/permissions` | `/api/admin/roles/{id}/permissions` | permission ID list | tenant + `users.manage` | no dedicated test | no browser E2E | IMPLEMENTED |
| GET | `/api/finance/summary` | `/api/finance/summary` | summary metrics | tenant + `finance.read` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/finance/sales` | `/api/finance/sales` | limit/offset and sale rows | tenant + `finance.read` | H2 tenant test | no browser E2E | TESTED |
| POST | `/api/finance/sales` | `/api/finance/sales` | items, discount/tax, posted totals | tenant + transaction + stock | H2 tenant test | no browser E2E | IMPLEMENTED |
| POST | `/api/finance/sales/{id}/refund` | `/api/finance/sales/{id}/refund` | reason/status/amount | tenant + transaction | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/finance/expenses` | `/api/finance/expenses` | limit/offset and expenses | tenant + `finance.read` | H2 tenant test | no browser E2E | TESTED |
| POST | `/api/finance/expenses` | `/api/finance/expenses` | amount/description/date/category/branch | tenant + `finance.write` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/finance/invoices` | none | invoice list/balances | tenant/permission | none | no | NOT STARTED |
| POST | `/api/finance/invoices` | none | customer/dates/tax/items | tenant/transaction/accounting | none | no | NOT STARTED |
| GET | `/api/finance/invoices/{id}` | none | invoice/items/credits | tenant/permission | none | no | NOT STARTED |
| POST | `/api/finance/invoices/{id}/payments` | none | payment date/amount/method/reference | tenant/transaction | none | no | NOT STARTED |
| GET | `/api/finance/invoices/{id}/credit-notes` | none | credit-note list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/finance/invoices/{id}/credit-notes` | none | reason/items/refund behavior | tenant/stock/accounting | none | no | NOT STARTED |
| GET | `/api/finance/customers` | none | customer list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/finance/customers` | none | name/email/status | tenant/permission | none | no | NOT STARTED |
| GET | `/api/operations/summary` | `/api/operations/summary` | product/low-stock/supplier counts | tenant + `operations.read` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/operations/products` | `/api/operations/products` | product/category/stock rows | tenant + `operations.read` | H2 tenant test | no browser E2E | TESTED |
| POST | `/api/operations/products` | `/api/operations/products` | product/pricing/stock fields | tenant + `operations.write` | H2 tenant test | no browser E2E | TESTED |
| POST | `/api/operations/products/{id}/movements` | `/api/operations/products/{id}/movements` | movement type/quantity/notes | tenant + atomic stock update | H2 tenant test | no browser E2E | IMPLEMENTED |
| GET | `/api/operations/suppliers` | none | supplier list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/operations/suppliers` | none | supplier fields | tenant/permission | none | no | NOT STARTED |
| GET | `/api/operations/purchase-orders` | none | purchase-order list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/operations/purchase-orders` | none | supplier/branch/items/total | tenant/transaction | none | no | NOT STARTED |
| POST | `/api/operations/purchase-orders/{id}/submit` | none | submitted state | tenant/workflow permission | none | no | NOT STARTED |
| POST | `/api/operations/purchase-orders/{id}/receive` | none | receipt/stock/cost updates | tenant/transaction/concurrency | none | no | NOT STARTED |
| GET | `/api/reports/summary` | none | report summary metrics | tenant/permission | none | no | NOT STARTED |
| GET | `/api/reports/financial` | none | date range/financial report | tenant/permission/decimal reconciliation | none | no | NOT STARTED |
| GET | `/api/forecast/summary` | none | forecast summary | tenant/permission | none | no | NOT STARTED |
| GET | `/api/risk/alerts` | none | risk alert list | tenant/permission | none | no | NOT STARTED |
| PATCH | `/api/risk/alerts/{id}/status` | none | status/reviewer/resolution | tenant/workflow permission | none | no | NOT STARTED |
| GET | `/api/decisions/scenarios` | none | scenario list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/decisions/scenarios` | none | assumptions/results | tenant/permission/decimal model | none | no | NOT STARTED |
| GET | `/api/decisions/scenarios/{id}` | none | scenario/detail/results | tenant/permission | none | no | NOT STARTED |
| GET | `/api/connect/imports` | none | legacy import history | tenant/permission | none | no | NOT STARTED |
| POST | `/api/connect/imports/preview` | none | file name/CSV preview | tenant/validation | none | no | NOT STARTED |
| GET | `/api/admin/overview` | `/api/admin/overview` | tenant admin counts | `users.manage` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/admin/users` | `/api/admin/users` | tenant user list | `users.manage` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/admin/branches` | `/api/admin/branches` | branch list | `users.manage` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/admin/departments` | `/api/admin/departments` | department list | `users.manage` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/admin/roles` | `/api/admin/roles` | roles/permissions | `users.manage` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/admin/audit-logs` | `/api/admin/audit-logs` | tenant audit history | `users.manage` | H2 tenant test | no browser E2E | TESTED |
| GET | `/api/admin/outbox/failures` | `/api/admin/outbox/failures` | failed event list | `users.manage` | Spring outbox test foundation | no browser E2E | IMPLEMENTED |
| POST | `/api/admin/outbox/events/{eventId}/replay` | `/api/admin/outbox/events/{eventId}/replay` | replay UUID/status | tenant + permission | Spring tenant test foundation | no browser E2E | IMPLEMENTED |
| POST | `/api/admin/branches` | `/api/admin/branches` | name/code | tenant + `users.manage` | H2 tenant test foundation | no browser E2E | TESTED |
| POST | `/api/admin/departments` | `/api/admin/departments` | name/code/branch | tenant + `users.manage` | H2 tenant test foundation | no browser E2E | TESTED |
| GET | `/api/documents` | none | search/category + document list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/documents/upload` | none | multipart; metadata/extraction | tenant/upload validation | none | no | NOT STARTED |
| GET | `/api/documents/versions/{group}` | none | document versions | tenant/permission | none | no | NOT STARTED |
| GET | `/api/documents/{id}/extraction` | none | extracted text/status | tenant/permission | none | no | NOT STARTED |
| POST | `/api/documents/{id}/review` | none | reviewed state | tenant/permission | none | no | NOT STARTED |
| GET | `/api/imports` | none | import batch/history | tenant/permission | none | no | NOT STARTED |
| POST | `/api/imports/upload` | none | multipart CSV/XLSX preview | tenant/file validation | none | no | NOT STARTED |
| GET | `/api/imports/templates/{type}` | none | downloadable CSV/XLSX blob | tenant/permission | none | no | NOT STARTED |
| POST | `/api/imports/{id}/validate` | none | mapping/row errors | tenant/transaction | none | no | NOT STARTED |
| POST | `/api/imports/{id}/commit` | none | committed records/status | tenant/atomic transaction | none | no | NOT STARTED |
| POST | `/api/imports/{id}/rollback` | none | rollback status | tenant/atomic transaction | none | no | NOT STARTED |
| GET | `/api/integrations/organisations` | none | available organisations | platform/tenant authorization | none | no | NOT STARTED |
| GET | `/api/integrations` | none | integration list | tenant/permission | none | no | NOT STARTED |
| POST | `/api/integrations` | none | connector/config payload | tenant/secret handling | none | no | NOT STARTED |
| POST | `/api/integrations/test` | none | connection result | tenant/permission/no credential leak | none | no | NOT STARTED |
| POST | `/api/integrations/{id}/activate` | none | activation/sync status | tenant/permission | none | no | NOT STARTED |
| POST | `/api/integrations/{id}/sync` | none | sync run/status | tenant/idempotency/retry | none | no | NOT STARTED |
| GET | `/api/events/stream` | `/api/events/stream` | SSE IDs/types/data; resume header | tenant + `integrations.manage` | no sustained reconnect test | no SSE browser E2E | IMPLEMENTED |

## Priority Matrix

| Priority | Domains | Cutover rule |
|---|---|---|
| P0 | Auth, session, organisation, permissions, account lifecycle, audit, outbox | Must pass account/session/tenant/revocation tests and reset delivery. |
| P1 | Finance, inventory, procurement | Must pass exact decimal, concurrency, rollback, tenant and reconciliation tests. |
| P2 | Reports, forecasting, risk, decisions | Must use real data and documented algorithms or explicitly remain unsupported. |
| P3 | Imports, documents, integrations | Must pass multipart, blob, validation, rollback, secret, retry and idempotency tests. |
| P4 | Browser, operations and PHP retirement | Must pass staging E2E and explicit cutover approval. |
