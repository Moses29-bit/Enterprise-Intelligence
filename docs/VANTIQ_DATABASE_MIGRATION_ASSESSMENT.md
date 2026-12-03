# VANTIQ — Database and Migration Assessment

**Assessment date:** 2026-12-03  
**Safety:** No production database was queried or changed. Neon review was read-only metadata inspection of the non-default `vantiq-phase3d-test` branch; no business row values were read.

## Executive conclusion

The repository contains a MariaDB schema/migration history and a PostgreSQL Flyway schema, and a Neon test branch records a successful Flyway V1 application. This establishes that a PostgreSQL schema deployment was performed on that branch. It does **not** establish that the correct source database was selected, that all source rows were migrated, or that business data is correct and recoverable.

The **13-table dump versus 51-table source export discrepancy is unresolved**. The repository references a 13-table dump at an external local path, which is not present for inspection. Historical migration documents report a 51-table source/profile, but the repository does not contain a complete 51-table data export or source-to-target row reconciliation. These are different pieces of evidence, not proof that either is a complete source-of-truth backup. The authoritative source and whether any data remain unmigrated are **NOT VERIFIED**.

**Production migration/cutover status: BLOCKED pending authoritative source identification, complete inventory, and reproducible reconciliation.**

## Evidence inventory

| Evidence | What it shows | What it does not show |
|---|---|---|
| `database/vantiq_schema.sql` | MariaDB-oriented baseline schema and business-domain tables. Current repository schema/migration inventory catalogs 51 legacy application table names. | It is not a data export, not proof of deployed schema state, and not proof that the live source has exactly these tables. |
| `database/migrations/001–012` | Incremental MariaDB schema/data adjustments; migration 009 is empty. | Successful application to the authoritative source was not re-run in this audit; an empty migration is not itself proof of a defect. |
| `backend/spring/src/main/resources/db/migration/V1__complete_vantiq_schema.sql` | PostgreSQL/Flyway schema covering the expected legacy application set plus `migration_checkpoints`. | It does not prove source rows, sequence values, constraints, or business totals were migrated. |
| Read-only Neon metadata | Non-default `vantiq-phase3d-test` branch has VANTIQ tables and successful Flyway V1 history, checksum `1531327758`. The listed schema corresponds to the application schema plus checkpoint/history tables (51 legacy application names + checkpoint + Flyway history = 53). | No production branch inspection, row counts, row content, source-versus-target comparison, or backup/restore test. |
| Historical migration documentation | `docs/migration/gate0-report.md`, `docs/migration/PROGRESS.md`, and `docs/migration/data-risks.md` mention a 51-table local DB profile / migration work. | Historical statements conflict with other reports and are not independently reproduced evidence of an available full export or production state. |
| 13-table dump reference | Existing documentation refers to a dump under `C:\xampp\mysql\backup\`. | The file is outside the repository and unavailable in this assessment; its date, origin, completeness, and relationship to the 51-table profile are unknown. |

## Schema and migration observations

- The MySQL/MariaDB schema and later migrations add business tables and tenant-scoped relationships; migration 008 includes `ledger_accounts` and `ledger_entries`.
- Spring Flyway V1 defines the PostgreSQL target and `migration_checkpoints`; Flyway adds its own `flyway_schema_history`.
- The read-only test-branch migration history indicates V1 succeeded. The test branch is a child of `production` with `init_source=parent-data`, so its inherited-data status must be treated as potentially sensitive until the owner confirms sanitization.
- The migration utility under `backend/spring/src/main/java/io/vantiq/migration/` includes resumable/checkpoint-oriented behavior. Its tests are unit tests; they are not a full load/reconciliation against a verified MariaDB export.
- MariaDB migration 009 is empty. Preserve it as historical migration evidence unless maintainers confirm it is safe to remove; do not rewrite applied migration history.
- MariaDB collation and PostgreSQL identity uniqueness may differ. Email normalization and duplicate detection need to be explicit before load.
- MariaDB `DATETIME` and PostgreSQL timestamp/time-zone semantics need an agreed source timezone and normalization rule.
- Both schema families include decimal types, but application-level PHP calculations cast values to floating point. Schema precision alone does not ensure monetary correctness.
- A complete evidence-backed inventory of indexes, constraints, orphan rows, sequences, migration checksums, and production backup state is **NOT VERIFIED**.

## Source-of-truth resolution plan

1. **Freeze evidence, not production:** ask the data owner for approved read-only access and immutable, dated copies of every candidate schema dump/export. Record source server/database identity, extraction command, timestamp, file size, and cryptographic checksum.
2. **Inventory each candidate independently:** count tables, columns, keys, constraints, triggers, views, and row counts. Determine exactly which 13 tables are present and which of the 51 expected application tables are absent; do not infer completeness from a table count alone.
3. **Name an authoritative source:** the accountable business/data owner must identify the live source and approve a consistent snapshot. Keep historical dumps as evidence, not as an implicit substitute.
4. **Reconcile schema:** compare the approved source schema with `database/vantiq_schema.sql`, migrations 001–012, and Flyway V1. Produce an explicit mapping for every source table/column, transformation, ignored field, and target constraint.
5. **Rehearse on isolated disposable copies:** run the complete migrator with no production credentials. Test restart/resume, duplicate/idempotency behavior, failures, foreign keys, nulls, numeric boundaries, and rollback/restore.
6. **Reconcile content:** compare per-table counts, primary-key coverage, canonical hashes, critical business totals (invoices, payments, stock, balances), and orphan/duplicate checks before sign-off. Use approved privacy-safe output; do not put row-level personal data in these reports.
7. **Prove recovery:** create a separately retained backup and demonstrate restore to a clean environment within agreed RPO/RTO before planning cutover.

## Safety and database exposure

The inspected test branch is non-default and inherited from `production`; neither inspected branch was marked protected in the available metadata. Project metadata showed public connections were not blocked and no IP allowlist was configured. This is not evidence of unauthenticated access, but it is insufficient for a production security sign-off. Protect branches, restrict access as policy allows, verify least-privilege roles, and confirm whether the test branch contains production-derived data before continuing.

No production connection, DDL, DML, reset, restore, or destructive operation was performed.

## Acceptance criteria before cutover

- An approved authoritative source and immutable snapshot are identified.
- All source and target application tables/columns have an explicit mapping; the 13-versus-51 discrepancy is explained with evidence.
- A full rehearsal completes with reproducible row counts, canonical checksums, referential integrity, and financial/inventory total reconciliation.
- Migration is idempotent and resumable; rollback and backup restore are demonstrated.
- Timezone, collation, decimal, identity/sequence, and duplicate-email transformations are approved and tested.
- Production/test branch protections, network access, and least-privilege credentials meet the organization's policy.
- A business/data owner signs the reconciliation report.

Related issues: VTIQ-01, VTIQ-07, VTIQ-08, VTIQ-17, and VTIQ-20 in the [technical debt register](VANTIQ_TECHNICAL_DEBT_REGISTER.md).
