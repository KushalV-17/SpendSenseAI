# Confirmed CSV imports (Phase 6)

Upload and mapping now create durable `import_batches` and `import_staging_rows` in PostgreSQL. Only explicit confirmation writes the transaction ledger. Flyway V3 adds these tables, their indexes and the transaction-to-batch foreign key without deleting existing data. No object storage is used.

## Browser workflow

1. Upload a synthetic CSV using **Preview CSV**. Map the date, description and amount fields as before.
2. Enter a distinct **account label** for each bank/account. Use the same label for subsequent imports from that account; comparison ignores case and whitespace. Reference must point to a bank transaction/reference ID, not a generic narration or payment-method field.
3. Validate the mapping. Changes invalidate the displayed preview; validate again before confirming.
4. Review possible duplicates. Every `DUPLICATE_CANDIDATE` needs an explicit **Import as a separate transaction** or **Skip this row** choice, including rows hidden by pagination/status filters. `EXACT_DUPLICATE` rows are always skipped.
5. Acknowledge review of inferred transaction types and uncategorised rows. If the file contains invalid rows, explicitly acknowledge rejecting them.
6. Select **Confirm import**. The server either commits the whole operation or rolls it back; no partial ledger rows remain on failure.
7. Inspect inserted/skipped/rejected/review-required counts. **Import history** shows the durable result and lets you resume unconfirmed drafts. **Keep draft for later** closes the dialog without cancelling it.

Signed amounts infer income/expense; debit/credit fields record the corresponding direction. No description heuristic silently converts rows into transfers or refunds. Inserted transactions are source `CSV_IMPORT`, currency `INR`, and linked to their batch. Phase 7 applies deterministic categorisation at insertion: unknown/low-confidence rows remain review-required; documented exact aliases or user rules may resolve a category. Review inferred types and edit transfers/refunds in the ledger as needed. Review-required count is a subset of inserted count, not another disposition. See [categorisation](CATEGORISATION.md).

## Lifecycle and retention

- `UPLOADED`: validated file parsed into raw staging records; zero transaction writes.
- `PREVIEWED`: mapping, account scope, normalised rows and a monotonically increasing preview version are persisted; still zero transaction writes.
- `CONFIRMED`: result, idempotency key and request digest are stored with the ledger write in one transaction. Raw cell arrays are cleared. Normalised rows, receipt fingerprints and outcomes remain for audit and duplicate protection. Mapping and cancellation are rejected for this state; edit individual transactions instead.
- `CANCELLED`: explicit cancellation removes staging records but retains batch metadata/history.
- `EXPIRED`: drafts expire 30 minutes after upload; remapping does not extend this. Access is rejected at expiry, and scheduled cleanup removes staging rows (up to 100 batches per minute) and marks metadata expired.

Unlike Phase 5, drafts survive backend restart. The draft limit remains 5 active batches per owner. The former global 20-session memory limit is removed because previews are now stored in PostgreSQL. File size, cell, row and column limits remain unchanged. Batch metadata and confirmed normalised receipt records are retained indefinitely; user data retention/account deletion is future work. The original file bytes are not stored; a SHA-256 file hash and raw/normalised staging records are stored. Cancelled/expired metadata retains file name/hash and counts.

## Duplicate rules

All identity checks are scoped to the current owner and the normalised account label. Header mapping and date-format choices are hashed in a canonical mapping identity. Amount uses exact decimal values; fallback fingerprint includes account, currency, date, positive amount, type and a Unicode/case/whitespace-normalised description.

`EXACT_DUPLICATE` means either:

- The same file hash, canonical mapping, logical row number and normalised payload were previously inserted; or
- A non-empty bank reference ID and normalised payload match a previously inserted receipt or an earlier row in this batch.

Exact matches are skipped, including after the original ledger transaction was edited or deleted. The immutable import receipt prevents a re-upload from resurrecting it. Skipped/rejected rows do not create inserted receipts. Bank reference case is preserved; account labels are normalised.

`DUPLICATE_CANDIDATE` means a fallback payload match or a reused reference with conflicting payload. Candidates include same-account ledger rows, manual ledger rows without an account label (account unknown), earlier rows in the file, and prior inserted receipts. Unknown-account manual matches require a decision rather than being automatically skipped. These can represent legitimate same-amount payments, so they require a user choice and are never silently dropped. If another import changes duplicate conditions after preview, confirmation rechecks inside the owner lock and may return 409 for fresh review. Within-file status from the CSV parser is also preserved conservatively.

Different account labels or owners never share exact reference matches. Incorrectly mapping a non-unique reference or reusing an account label for different accounts can create misleading matches; the mapping UI asks for explicit account/reference selection.

Duplicate lookups are batched by relevant reference/fingerprint/file keys; they do not perform an SQL round trip for every CSV row. Live-ledger fallback candidates are narrowed by owner, dates and amounts and compared within account scope.

## Atomic confirmation and retry contract

`POST /api/v1/imports/{id}/confirm` accepts:

```json
{
  "idempotencyKey": "unique-client-generated-key",
  "previewVersion": 1,
  "acknowledgeReview": true,
  "acceptRejectedRows": true,
  "decisions": {"3": "SKIP", "8": "IMPORT"}
}
```

- Keys must be non-blank and at most 120 characters; the browser generates and retains a UUID for the current preview.
- The preview version must match the latest saved mapping. Unknown rows/decisions return 400; stale previews, missing acknowledgements, unresolved candidates or key conflicts return 409.
- Same-owner imports acquire the user's PostgreSQL row lock before reading duplicate state. This serialises overlapping confirmations across batches/instances. The unique `(user_id,idempotency_key)` constraint also prevents cross-batch key reuse.
- A confirmed batch accepts only the original key and the same canonical request choices/version. It returns the original recorded result without inserting again, including after draft expiry, restart, or later ledger edits/deletion.
- A different key or changed request on a confirmed batch returns 409. Same key reused for another batch returns 409. Failed/rolled-back confirmations do not consume the key.
- A successful browser confirmation refreshes the ledger. If a response is lost, the browser queries batch detail to recover a committed result; retrying an uncommitted request keeps the same key.

Returned result: `importId`, `status`, `inserted`, `skipped`, `rejected`, `reviewRequired`. Inserted + skipped + rejected equals batch row count. Invalid rows are rejected only after acknowledgement; exact duplicates and explicit skips count as skipped. Review-required counts inserted rows still flagged after deterministic rule evaluation.

## Verification

`./mvnw -o clean verify` runs H2-backed tests for preview/staging persistence, history, cancellation/expiry, owner/account boundaries, stale versions, duplicate decisions, atomic rollback, retry safety and concurrent confirmation of one or two batches. Browser/component tests cover acknowledgement, decisions, retry keys, recovery after a lost response, result counts and history/resume.

The confirmation suite can also run against a disposable PostgreSQL database. Set `IMPORT_TEST_DATABASE_URL`, `IMPORT_TEST_USER`, `IMPORT_TEST_DRIVER=org.postgresql.Driver`, `IMPORT_TEST_DIALECT=org.hibernate.dialect.PostgreSQLDialect`, `IMPORT_TEST_DDL=validate`, `IMPORT_TEST_FLYWAY=true`, and run `./mvnw -Dtest=CsvConfirmationIntegrationTest test`. Use only an isolated database: this suite applies migrations and inserts synthetic rows. Never point it at Neon/user data. The suite was run against local PostgreSQL 16, including migration and legacy-table preservation checks. No live Neon schema/data changes are required to review this PR; V3 runs on the next configured backend startup.
