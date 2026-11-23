# Implementation Plan: PHP/MySQL to Spring Boot/Neon PostgreSQL

**Project**: VANTIQ Enterprise Intelligence

## Technical Framework

- **Current backend**: PHP application with MySQL/MariaDB and a React/TypeScript frontend.
- **Target backend**: Java 25, Spring Boot 3.4.12, Maven, PostgreSQL through Neon.
- **Existing target foundation**: `backend/spring/` contains auth/security, health,
  error-envelope, Flyway schema, data-migrator, and focused tests; the API
  compatibility inventory records that health is the only implemented API route.
- **Frontend**: React/TypeScript/Vite; API and cookie/CSRF handling are centralized
  in `frontend/src/services/api.ts`.
- **Behavior authority**: The PHP backend, SQL/migrations, current frontend
  contracts, and PHP tests. The incomplete SQL dump is not a data source for this
  implementation.

## Overview

Replace the PHP/MySQL runtime with a Spring API backed by Neon PostgreSQL while
preserving PHP-observable behavior. Complete and validate backend behavior in
vertical slices, connect the React client to the compatible Spring API, and keep
the PHP source available as the behavior reference and rollback option.

- Preserve authentication, authorization, tenant boundaries, endpoint contracts,
  business rules, uploads/imports, events, and error behavior.
- Validate only in local or disposable test environments.
- Do not migrate data, access or modify production Neon, perform a production
  cutover, or delete PHP files in this plan.

## Migration Impact Summary

| Application | Original Service | Target Service | Authentication | Comments |
|---|---|---|---|---|
| VANTIQ | PHP / MySQL | Spring Boot / Neon PostgreSQL | PHP-compatible session and CSRF behavior | No data cutover |
| VANTIQ UI | React client for PHP API | React client for Spring API | Cookie credentials and CSRF | Preserve API contracts |

## Scope and guardrails

- Before implementation edits, inspect the current PHP routes/services/tests,
  Spring and React sources, and `git status`; compare with the inspection recorded
  during planning. Preserve all pre-existing work and generated artifacts.
- The worktree already has modified compiled files under
  `backend/spring/target/`. Do not clean, overwrite, or treat those binaries as
  source-of-truth changes. Never use a broad clean/reset operation.
- PHP/MySQL remains the source of truth for behavior. Capture contracts and
  representative behavior from PHP before porting; do not substitute empty or
  success-shaped placeholder endpoints.
- Preserve the shared `{success,data,error}` envelope, existing route names,
  snake_case fields, session-cookie/CSRF flow, frontend error handling, and
  permission identifiers unless a behavior difference is explicitly justified
  and tested.
- Verify tenant identity from the authenticated principal for every tenant-owned
  query and write. Cover cross-tenant access, role/permission checks, throttling,
  password reset anti-enumeration, session invalidation, and last-owner
  protection.
- The schema dump is incomplete (13 of 51 inventoried tables), one SQL migration
  is empty, and no data migration is in scope. Do not claim data completeness,
  execute the migrator, or make production cutover claims.
- Use local/test-only databases and mail sinks/mocks. Do not request, store, or
  use production credentials or query, migrate, or write production Neon.
- Keep PHP files and the current deployment intact. Conditional PHP retirement
  is out of scope until a separately approved Spring activation/cutover.
- Update only directly related API/auth/deployment guidance and inventories;
  document that data migration and production activation remain pending.

## Implementation and validation sequence

The executable task breakdown is in `.metadata/tasks.json`.

1. Freeze a behavior baseline from the PHP source, existing PHP test suite,
   route inventory, database DDL/migrations, and current frontend call sites.
2. Implement Spring identity, session/CSRF, authorization, tenant administration,
   health, and error-contract parity.
3. Implement tenant-scoped business and administration APIs, preserving
   calculations, transactions, response shapes, and state transitions.
4. Implement document/import/integration workflows and SSE/outbox behavior,
   including multipart, downloadable-file, replay, and event-resume contracts.
5. Connect React to Spring using the existing centralized client, then update
   directly related documentation.
6. Run focused local/test-only compatibility and security tests; compare
   representative responses and business outcomes with the frozen PHP baseline.
   Run the Spring build/tests, relevant PHP regression tests, and frontend checks
   using the repository's existing scripts. Do not contact production services.
7. Stop before production credentials, live-data migration, irreversible
   deletion, or traffic cutover. Report unimplemented behavior and validation
   limits explicitly.

## Open Questions & Questionnaire

- [ ] Confirm the exact approved non-production PostgreSQL test target and
  credentials before any test requiring a remote database. Until confirmed, use
  local/disposable PostgreSQL or test doubles only.
- [ ] Confirm the approved password-reset delivery sink/provider for non-production.
  Until confirmed, test through a local capture/mock and do not send real email.

