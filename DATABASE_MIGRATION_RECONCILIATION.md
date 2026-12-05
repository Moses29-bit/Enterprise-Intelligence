# VANTIQ Database Migration Reconciliation

**Updated:** 2026-12-05
**Status:** BLOCKED - source authority and live source export are not verified

## Current Evidence

- Repository inventory identifies 51 application tables plus migration metadata.
- A 13-table SQL dump is available under an external XAMPP backup path and contains 72 columns and 10 insert statements.
- The 13-table dump is not a full 51-table export.
- The Spring Flyway V1 migration was applied once to the dedicated Neon test branch `vantiq-phase3d-test`.
- No source data rows have been reconciled to PostgreSQL.
- No production Neon or production MariaDB data was modified.

## Required Reconciliation

1. Identify and checksum the authoritative MariaDB dump.
2. Restore it only to a disposable MariaDB instance.
3. Record exact source server version, SQL mode, table engines, row counts, schemas, keys, and migration history.
4. Rehearse Flyway and data conversion against a disposable PostgreSQL destination.
5. Reconcile:
   - table and column inventory;
   - primary and unique keys;
   - foreign keys;
   - source/target row counts;
   - deterministic source/target row hashes;
   - identity sequences;
   - financial totals;
   - tenant relationships;
   - historical relationships and nullability.
6. Report all conflicts and stop on mismatch or constraint failure.
7. Preserve existing Neon records; insert only missing or demonstrably identical data.
8. Never truncate, overwrite, or silently discard records.
9. Obtain data-owner and operational approval before any production cutover.

## Blockers

- Complete MariaDB source export or live read-only source connection.
- Approved Neon test credentials and non-production database owner.
- Restore-tested MariaDB disposable instance.
- Independent financial and row-count reconciliation owners.
