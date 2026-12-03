# VANTIQ — Testing Assessment

**Assessment date:** 2026-12-03  
**Method:** Non-destructive focused checks. PHP database integration that writes/deletes records and the gated Neon integration test were not run.

## Results executed

| Check | Result | Scope and limitation |
|---|---|---|
| `php tests/run.php` | **Passed: 32** | Custom PHP test suite in isolated/local context; not a live MySQL production test. |
| `php tests/business.php` | **Passed: 6** | Business repository/workflow assertions; no live source DB. |
| `php tests/workflows.php` | **Passed: 10** | Workflow-focused PHP assertions. |
| `php tests/data_workspaces.php` | **Passed: 21** | Import/data-workspace tests; does not establish real external integration or large/hostile-file safety. |
| `php tests/outbox.php` | **Passed: 16 assertions** | Local outbox behavior; deployed worker scheduling and delivery not tested. |
| `php tests/lint.php` | **Passed** | PHP lint check only. |
| Spring `mvn test` | **Passed: 10 reported, 0 failures, 0 errors, 1 gated skip** | Executed from a temporary source copy to avoid writing into tracked/generated build outputs. One Neon integration test is gated by `VANTIQ_NEON_INTEGRATION=true`; it was not run. No production database integration was attempted. |
| Frontend TypeScript check | **Passed** | Type checking only; not a browser interaction or accessibility test. |
| Frontend Vite production build | **Passed** | Build output was directed to a temporary location. A successful build does not prove browser behavior. Output included an approximately 5.4 MB Material Symbols font and a large analytics chunk. |
| Application assessment action | **Canceled** | The assessment action returned Canceled; no AppCAT report was produced. |

The targeted checks above passed. They do not constitute a complete application test pass.

## Checks intentionally not run

- `tests/mysql_integration.php`: it writes/deletes test records in its configured database. It was not run to avoid unintended database changes.
- Gated `NeonJdbcIntegrationTest`: disabled unless `VANTIQ_NEON_INTEGRATION=true`; the test may write synthetic records. It was not enabled.
- Production MariaDB/Neon integration, production branch inspection, and data migration tests: not run.
- Browser UI/E2E, authentication and authorization journeys, cross-tenant attacks, screen-reader/keyboard tests, performance profiling, DAST, and malicious-file tests: not run.
- External integrations, background scheduling, production SSE behavior, backup/restore, and disaster recovery: not run.

## Existing coverage and gaps

| Area | Existing evidence | Missing release-level evidence |
|---|---|---|
| PHP unit/workflow behavior | Several focused custom suites pass. | Financial boundaries, concurrent stock races, full role/tenant matrices, live MySQL schema parity, and full native-versus-import side effects. |
| Spring | JUnit tests cover health/auth/tenant guards/migration utility/legacy password encoding; current suite passes with one gated skip. | Full controller/API parity, PostgreSQL concurrency, reset email delivery, disabled-account/session revocation, actual migration of a complete source export. |
| Frontend | TypeScript check and Vite build pass. | Browser sign-in/session expiry, forms, loading/error/empty states, permissions, responsive behavior, accessibility, and route-to-backend E2E. |
| Database | Flyway schema applied on the inspected test branch. | Complete source inventory, full row migration, count/hash reconciliation, migration failure/resume test against disposable source/target, rollback and restore. |
| Security | Source controls and focused tenant/permission tests exist. | DAST, abuse/rate-limit testing, CSRF/browser checks, upload scanning, production headers/CORS/secret-store review, and independent retest. |
| CI | Workflow includes Composer validation; the PHP test step is commented. | Required gates for PHP suites, Spring tests/package, frontend typecheck/build, migration checks, and browser/API tests. |

## Recommended test gates

1. **Every pull request:** PHP lint and all focused suites; Spring unit tests/package; frontend typecheck/build; dependency/security scan; migration static validation.
2. **Backend/API:** synthetic contract suites for every required PHP/Spring route, role, organization boundary, request validation, transaction, and error shape.
3. **Financial/inventory:** exact decimal boundary cases; balanced journal invariant; partial payments/credits/refunds; concurrent stock decrement; native/import parity.
4. **Database:** disposable MariaDB and PostgreSQL integration environments; complete migration rehearsal; count/hash/referential/financial reconciliations; failure/resume/restore.
5. **Browser:** Playwright or equivalent for onboarding, login/logout/expiry, finance, inventory, imports, documents, role denial, tenant isolation, error/empty states, responsive and accessibility checks.
6. **Release:** staging smoke tests, load/performance checks against agreed SLOs, security retest, backup restore drill, and signed business/data-owner acceptance.

## Interpretation

The available test evidence supports that selected code paths compile and their focused tests pass. It does **not** support claims that VANTIQ works end to end in a browser, is compatible with production data, or is safe to cut over. Keep those claims marked **NOT VERIFIED** until the recommended gates run in controlled environments.

Related issues: VTIQ-01, VTIQ-04 through VTIQ-07, VTIQ-16, VTIQ-17, and VTIQ-18 in the [technical debt register](VANTIQ_TECHNICAL_DEBT_REGISTER.md).
