# Database foundation

SpendSense AI uses Neon as a PostgreSQL database. Schema changes are versioned with Flyway under `backend/src/main/resources/db/migration`. `V1__ledger_foundation.sql` is additive: it creates user ownership, categories, and transactions, then seeds system categories. It does not delete or modify existing tables. The existing Neon database has a legacy `service_probes` table, so its first Flyway run must baseline the current schema at version 0 before applying V1. This setting is configurable, defaults to off, and is enabled in the local example settings for this database.

## Tables

- `users` holds stable owner IDs and future identity metadata. Authentication is not implemented yet; no passwords are stored. V2 creates one synthetic local owner (`local@spendsense.invalid`) for the current single-user API.
- `categories` contains system defaults (`user_id` is null) and can later hold user-owned categories. Active category names are unique by type for system categories and per owner for custom categories.
- `transactions` stores positive `NUMERIC(18,2)` amounts, transaction date, currency, type, description, optional category and merchant, categorisation metadata, source, and review state.

The transaction `user_id` foreign key is required for ownership scoping in later API work. Refunds, reversals, transfers, and unknown records have separate transaction types. They are not forced into income or expense types.

## Constraints and indexes

- Transaction amount must be greater than zero; direction comes from transaction type.
- Currency must be three uppercase letters; type, source, and categorisation source are restricted to supported values.
- Categorisation confidence, when present, must be between 0 and 1.
- Transaction ownership references `users`; category references use `ON DELETE RESTRICT` so referenced records cannot be removed accidentally.
- Indexes cover user/date, user/type/date, user/category/date, user/merchant, and user/fingerprint lookups.
- Category names may be reused after a category is archived; active names are unique within their owner and type.

## Defaults and local API owner

V1 seeds the documented system income and expense categories. V2 adds the synthetic local owner needed by the initial transaction API. It does not seed transactions; repository tests use an isolated in-memory H2 database and synthetic records. The local owner is not an authentication mechanism and should be replaced with authenticated user resolution before exposing the API to other users or networks.

Flyway runs on backend startup. Migrations are recorded by Flyway and will not be applied again on subsequent starts. Use the direct, unpooled Neon connection for schema migrations.

## CSV imports (V3)

`import_batches` stores owner-scoped upload metadata, mapping/version, lifecycle, idempotency key/request digest and recorded result. `import_staging_rows` stores raw cells and normalised preview rows before confirmation, then retains insertion receipts/outcomes after raw cells are cleared. Transaction `import_batch_id` now has a foreign key to its batch. V3 adds tables/indexes and this relationship without deleting the ledger or legacy probe table. See [CSV import lifecycle](CSV_IMPORTS.md).

## Merchant rules (V4)

`merchant_rules` stores owner-scoped original matching keys, corrected display names, exact transaction types and category targets. Its unique key is `(user_id, merchant_key, transaction_type)`. `transactions.merchant_match_key` separates source identity from a corrected display. V4 backfills missing confidence for existing non-null manual categories only; raw descriptions and category choices are preserved. See [categorisation rules](CATEGORISATION.md).
