# VANTIQ Final Single-Backend Architecture

**Updated:** 2026-12-05
**Target state:** React/TypeScript + Java Spring Boot + Neon PostgreSQL

## Target

```text
React/TypeScript
       |
       | HTTPS, one VITE_API_BASE_URL, cookies/CSRF or approved replacement
       v
Spring Boot modular backend
       |
       | Spring Security, tenant context, validation, transaction boundaries
       v
PostgreSQL/Neon
```

## Required Spring Domains

- Identity and organisation administration
- Customer and supplier management
- Product, stock, movement and inventory valuation
- Sales, invoicing, payments, credits and refunds
- Expense, chart-of-account, journal and reconciliation services
- Procurement and goods receipt
- Forecasting, risk, decisions and reporting
- Documents, imports and integration adapters
- Audit, outbox, notifications, SSE and operational health

## Architecture Rules

- Use modular domain packages rather than oversized controllers.
- Derive tenant identity from server-authenticated session/principal state.
- Revalidate account status, session version and organisation status on protected operations.
- Use Spring transactions and database locking/conditional updates for financial and inventory writes.
- Use `BigDecimal` and PostgreSQL `NUMERIC` for financial values.
- Emit balanced journal entries for completed business transactions.
- Preserve existing JSON envelopes and route contracts until an approved frontend migration.
- Keep PHP as a recoverable reference until the retirement gate passes.

## Exit from Target

The final architecture is not established until PHP is disabled in staging, frontend browser flows pass against Spring, data is reconciled, and PHP is removed only after explicit cutover approval.
