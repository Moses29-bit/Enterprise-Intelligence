# VANTIQ PHP Retirement Checklist

**Updated:** 2026-12-05
**Current gate:** NOT READY

PHP remains active and recoverable. Do not remove or disable PHP until every blocker below is closed.

## Mandatory Gates

- [ ] Complete PHP file inventory and API parity matrix.
- [ ] Spring implementation for every required PHP route/workflow.
- [ ] Authentication, reset delivery, sessions, throttling and revocation verified.
- [ ] Cross-tenant and unauthorized-operation tests passed.
- [ ] Finance, inventory and procurement reconciliation passed.
- [ ] General ledger balanced and reconciled.
- [ ] Imports, documents and integrations verified or explicitly retired.
- [ ] Real data migration and reconciliation passed.
- [ ] Identity sequences and foreign/unique keys validated.
- [ ] Frontend calls only verified Spring equivalents.
- [ ] One configurable API base URL and consistent session/CSRF/SSE behavior.
- [ ] Spring staging deployment passed.
- [ ] Browser acceptance tests passed.
- [ ] Backup and restore drill passed.
- [ ] Background jobs and PHP-only runtime dependencies identified.
- [ ] PHP staging disabled and full frontend/Spring acceptance passed.
- [ ] Explicit business/technical production cutover approval obtained.
- [ ] Recoverable PHP archive stored outside the active repository.
- [ ] PHP removed from active application and obsolete runtime/configuration removed.
- [ ] All tests rerun after removal.
- [ ] Final Spring-only architecture health verified.
