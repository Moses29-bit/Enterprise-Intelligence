# VANTIQ Spring Implementation Status

**Updated:** 2026-12-05
**Scope:** Current source implementation and existing test evidence

## Overall Status

**NOT PRODUCTION CUTOVER READY**

The Spring foundation has 32 of 73 PHP API surfaces mapped. Matching route names are not proof of parity. Authentication and selected finance/operations/admin/outbox slices exist, but invoice/payment/credit, procurement, reporting, intelligence, documents, imports, integrations, and complete browser acceptance remain incomplete.

## Domain Status

| Domain | Status | Evidence | Primary blockers |
|---|---|---|---|
| Health | TESTED | Spring health controller and test suite | no live staging gate |
| Authentication | TESTED | CSRF, login/register/logout/me, password policy (12-72 bytes), session lifecycle, account/organisation/session revocation and H2 parity tests | Real SMTP delivery is configured only through environment; live mail sink/browser E2E remains BLOCKED |
| Organisation/admin | TESTED | organisation read/update, branch/department list/create/update, users, roles, permissions, role assignment/audit and H2 parity tests | full browser admin workflow and live cross-tenant penetration testing remain pending |
| Sales/expenses | TESTED | summary, sales/refund, expenses H2 tests | concurrent stock decrement; accounting postings |
| Inventory | IMPLEMENTED | product and stock movement routes | conditional update/locking, overselling and concurrency tests |
| Invoices/payments/credits | NOT STARTED | no Spring routes/workflows | implement PHP parity and reconciliation |
| Procurement | NOT STARTED | no Spring routes/workflows | PO approval, receipt, weighted cost and stock/ledger tests |
| Reports/analytics | NOT STARTED | no complete report routes | data rules, reconciliation, forecasting/risk/decision scope |
| Documents | NOT STARTED | no Spring routes | storage, malware, validation, extraction and authorization |
| Imports | NOT STARTED | no Spring routes | multipart, mapping, validation, commit/rollback and downstream effects |
| Integrations | NOT STARTED | no Spring routes | provider contracts, secret handling, sync history, retry/idempotency |
| Outbox/SSE | IMPLEMENTED | failure/replay/SSE source | worker, sustained SSE, reconnect and delivery monitoring |
| Database migration | BLOCKED | Flyway V1 applied to Neon test branch | authoritative MariaDB export, live row reconciliation, Neon apply approval |

## Highest-Priority Next Work

1. Verify SMTP delivery in an approved non-production mail environment.
2. Run browser E2E authentication and organisation-administration journeys against Spring.
3. Fix atomic/concurrency-safe stock decrement and sale/refund behavior.
4. Port invoice, payment, credit/refund and financial reconciliation workflows with BigDecimal and balanced postings.
5. Complete procurement, reports/intelligence, documents/imports and integrations before cutover.
