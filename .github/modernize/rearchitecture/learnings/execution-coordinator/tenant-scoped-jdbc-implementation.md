# Tenant-Scoped JDBC Implementation

Use JDBC session-derived organisation scoping and explicit permission checks for migration API slices.

## What Happened

During PHP-to-Spring execution, partial business APIs were implemented with JdbcTemplate so tenant
identity and decimal/stock mutations could be verified with H2 test data.

## Takeaway

- Derive organisation and user IDs from server session attributes.
- Validate every tenant-owned read/write with both organisation ID and permission.
- Use real transactions for sales/refunds/stock movements.
- Keep PostgreSQL-specific SQL behind local/test H2-compatible alternatives or generated-key helpers.
- Never use Neon production credentials or claim data migration from test progress.

## History

- 2026-11-22 (php-to-spring-neon/002-007): initial
