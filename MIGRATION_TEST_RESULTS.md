# VANTIQ Migration Test Results

**Updated:** 2026-12-05

## Existing Evidence

| Check | Result | Scope |
|---|---|---|
| PHP test runner | 32 passed in existing report | local/focused; no live MariaDB |
| PHP business/workflow suites | 16+ passed in reports | local/focused |
| PHP outbox suite | 16 assertions passed | local/focused |
| PHP lint | passed historically | syntax only |
| Spring Maven tests | 10 reported pass, 1 gated skip | H2/local |
| Frontend typecheck/build | passed | build/type safety only |
| Neon JDBC integration | not run | credentials/environment gated |
| PHP live MySQL integration | not run | may write/delete records |
| Browser E2E | not run | no configured Playwright/suite |

## Phase 1 — Authentication and Organisation Administration

**Result:** Spring suite passed with 15 tests, 0 failures, 1 gated Neon skip.

| Check | Result |
|---|---|
| Spring auth/admin H2 suite | 8 auth parity tests passed |
| Spring tenant API suite | 1 passed |
| Spring health suite | 1 passed |
| Migration utility suite | 2 passed |
| Password encoder suite | 1 passed |
| Tenant guard suite | 1 passed |
| Neon JDBC suite | 1 skipped by environment gate |
| Frontend typecheck | passed |
| Frontend production build | passed |

Covered by Phase 1 tests:

- duplicate registration;
- password 12-72 byte validation mismatch;
- login/logout/session behaviour;
- disabled-account and organisation-status enforcement;
- session version revocation;
- expired reset-token rejection;
- anti-enumeration unknown reset request;
- cross-tenant account status denial;
- organisation update;
- permission listing;
- branch and department tenant scoping.

Still BLOCKED:

- real SMTP password-reset delivery;
- live MariaDB/Neon data integration;
- browser E2E auth/admin journeys;
- live cross-tenant penetration testing.

## Required Release Evidence

- Executable PHP/Spring contract suite for every required route.
- Exact decimal and rounding tests.
- Balanced general-ledger reconciliation tests.
- Concurrent stock overselling tests.
- Partial/full payment, credit, refund and procurement rollback tests.
- Cross-tenant authorization/tenant-isolation test matrix.
- Session revocation and disabled-account tests.
- Password-reset delivery and single-use-expiry tests.
- Multipart upload and hostile-file tests.
- SSE reconnect and resume tests.
- Disposable MariaDB-to-PostgreSQL migration rehearsal.
- Row count/hash/relationship/financial reconciliation.
- Frontend browser journeys against Spring staging.

No route or workflow is marked VERIFIED until these evidence classes are produced for that workflow.
