# API

The local backend listens on `127.0.0.1:8080` by default. It currently uses a single synthetic local owner; authentication is not implemented. Do not expose this API to other users or networks until authentication and authorization are in place.

## Health

### `GET /health`

Checks database connectivity and returns a short status without connection details.

## Transactions

### `POST /api/v1/transactions`

Creates a manual transaction for the local owner. Returns `201 Created` and the created transaction.

Example request:

```json
{
  "transactionDate": "2026-12-05",
  "amount": 425.50,
  "type": "EXPENSE",
  "description": "Groceries",
  "merchant": "Local Market",
  "categoryId": null,
  "accountLabel": "Everyday account",
  "notes": "Weekly shopping"
}
```

Required fields are `transactionDate`, positive `amount` (up to 2 decimal places), `type`, and non-blank `description`. `type` is one of `INCOME`, `EXPENSE`, `REFUND`, `REVERSAL`, `TRANSFER`, or `UNKNOWN`. `merchant`, `categoryId`, `accountLabel`, and `notes` are optional. A supplied category must exist, be active, belong to the local user or be a system category, and be compatible with the transaction type.

### `GET /api/v1/transactions`

Returns only the current local owner's transactions and totals. Filters combine with AND; dates are inclusive. Omitting dates returns all dates. Example:

```text
/api/v1/transactions?from=2026-11-01&to=2026-11-30&type=EXPENSE&page=0&size=20&sort=transactionDate,desc
```

| Parameter | Behaviour |
| --- | --- |
| `from`, `to` | Optional dates in `YYYY-MM-DD` format; `from` must not exceed `to`. |
| `type` | Exact transaction type, such as `EXPENSE` or `REFUND`. |
| `categoryId` | Exact category UUID. |
| `merchant` | Case-insensitive merchant substring. |
| `source` | `MANUAL` or `CSV_IMPORT`. |
| `needsReview` | `true` or `false`. |
| `search` | Case-insensitive substring in description OR merchant. |
| `page` | Zero-based page number; default `0`, minimum `0`. |
| `size` | Page size; default `20`, allowed range `1–100`. |
| `sort` | `transactionDate`, `amount`, or `createdAt`, followed by `,asc` or `,desc`; default `transactionDate,desc`. |

Search strings are trimmed; blank strings are ignored. `%` and `_` are treated literally. Sorting adds ascending UUID order to break ties. Offset pagination can shift when records change between requests.

The response contains `content` (transaction objects), `page`, `size`, `totalElements`, `totalPages`, `first`, and `last`. Empty results and pages beyond the final page return an empty `content` array with HTTP 200. Invalid filters, pagination, or sort return HTTP 400.

### `GET /api/v1/transactions/{id}`

Retrieves a transaction by UUID for the local owner. Returns `404 Not Found` when it does not exist or is not owned by that user.

### `PUT /api/v1/transactions/{id}`

Replaces the editable fields of a transaction owned by the local user. Send the same fields as the create request; date, amount, type, and description are required. Omitted or null optional fields clear the previous merchant, category, account label, or notes. Returns HTTP 200 with the updated transaction.

Category checks are the same as creation. A supplied category is recorded as `MANUAL`; clearing it sets categorisation to `UNRESOLVED`. Updating resets categorisation confidence and recomputes `needsReview` (true when uncategorised or type is `UNKNOWN`). Owner, currency, creation time, and original source are preserved. The response includes the updated timestamp.

### `DELETE /api/v1/transactions/{id}`

Permanently deletes an owned transaction and returns HTTP 204 with no body. Missing transactions and another owner's transactions return HTTP 404 for both update and delete. A repeated delete returns HTTP 404. Delete has no undo operation.

## Categories

### `GET /api/v1/categories`

Returns an array of `{id, name, type}` category options, sorted by name and ID. Includes only active system/unowned categories and categories owned by the current user. Archived and other users' categories are excluded. The browser uses these options for forms and filters.

## CSV preview sessions

- `POST /api/v1/imports`: multipart form with a `file` field; returns HTTP 201, an `importId`, `UPLOADED` status, `expiresAt`, headers, first 5 raw sample records, and total row count.
- `GET /api/v1/imports/{id}/preview`: returns the current uploaded or mapped preview.
- `POST /api/v1/imports/{id}/mapping`: validates the mapping and returns `PREVIEWED` status, summary counts, and all parsed rows with statuses/messages.
- `DELETE /api/v1/imports/{id}`: discards the preview and returns HTTP 204. Missing/expired/other-owner sessions return 404.

Example mapping body:

```json
{
  "dateColumn": "Date",
  "descriptionColumn": "Narration",
  "debitColumn": "Withdrawal",
  "creditColumn": "Deposit",
  "amountColumn": null,
  "balanceColumn": "Balance",
  "referenceColumn": "Reference",
  "dateFormat": "dd/MM/yyyy",
  "accountLabel": "Synthetic savings"
}
```

`accountLabel` is required (maximum 120 characters) and scopes duplicate checks to one account. Map a signed `amountColumn` instead of debit/credit if needed; selected column names must exist and be used only once. File/mapping problems return HTTP 400, oversized uploads return 413, and exhausted preview capacity returns 429. Row errors appear in HTTP 200 preview results rather than rejecting the whole mapping.

The summary contains `totalRows`, `validRows`, `invalidRows`, `possibleDuplicates`, and `needsReview`. Rows contain `rowNumber`, `date`, `description`, `amount`, `type`, `balance`, `reference`, `status`, and `messages`. Upload and mapping do not save transactions. See [CSV preview rules](CSV_PREVIEW.md) for supported formats and [confirmed imports](CSV_IMPORTS.md) for persistence, duplicate review and retries.

## CSV confirmation and history

- `POST /api/v1/imports/{id}/confirm`: accepts `idempotencyKey`, `previewVersion`, `acknowledgeReview`, `acceptRejectedRows`, and `decisions` (row-number keys with `IMPORT`/`SKIP`). Returns HTTP 200 with durable inserted/skipped/rejected/review-required counts. Writes are atomic. Missing review choices, stale mapping, confirmed-batch changes or key conflicts return 409.
- `GET /api/v1/imports?page=0&size=20`: current-owner batch history, newest first. Page is zero-based; size is 1–100. Returns `content`, `page`, `size`, `totalElements`, `totalPages`.
- `GET /api/v1/imports/{id}`: current-owner batch metadata/status and recorded result, including cancelled/expired/confirmed states. Other owners' batches return 404.

Previews now include `previewVersion` and saved `mapping`, allowing drafts to resume after a restart. `EXACT_DUPLICATE` rows are automatically skipped; ambiguous `DUPLICATE_CANDIDATE` rows require explicit decisions. Draft cancellation keeps metadata/history and removes staging rows. Confirmed imports cannot be cancelled/remapped; retry confirmation with the original key and same request to retrieve the saved result.

See [CSV confirmation contract](CSV_IMPORTS.md) for request examples, identity scope, invalid-row acknowledgement and retention.

## Categorisation and merchant rules

- `POST /api/v1/transactions/{id}/category`: correct `categoryId`/`merchant` and optionally set `saveRule=true` for future matching transactions. Current non-null corrections are recorded as `MANUAL` and protected. Category null explicitly leaves the transaction unresolved.
- `POST /api/v1/transactions/{id}/recategorise`: optional `{ "overrideManual": false }` body; manual selections remain protected unless explicitly overridden.
- `GET /api/v1/merchant-rules`: current-owner rules, including original `matchMerchant`, corrected `merchant`, `type`, `categoryId`, `categoryName` and rule `id`.
- `DELETE /api/v1/merchant-rules/{id}`: remove an owned rule, HTTP 204; does not rewrite existing transactions.

Transaction responses now include `categorisationConfidence` and `manualLocked`. Listing supports `uncategorised=true|false`, in addition to `needsReview`. Create/PUT without a category can apply deterministic rules; non-null user categories remain manual. Raw descriptions are preserved as supplied, including whitespace. CSV result `reviewRequired` counts inserted rows still needing review after rule evaluation.

See [deterministic categorisation](CATEGORISATION.md) for exact synthetic aliases, safe keyword rules, confidence levels, owner/type scope and explicit manual override.

## Reports (Phase 8)

All report endpoints accept optional `from`/`to` together and `currency` (default INR). Omit both dates for the current calendar month in the user's timezone (default Asia/Kolkata). Date ranges are inclusive, at most 3,660 days, years 1900–9998. Responses include currency and an explicit period with timezone and start-inclusive/end-exclusive instants. Monetary values and percentages are decimal strings; undefined rates are JSON null.

- `GET /api/v1/reports/overview`: `totals`, `coverage`, core definition and refund-adjustment notice.
- `GET /api/v1/reports/income-breakdown`: INCOME category/source buckets and total.
- `GET /api/v1/reports/expense-breakdown`: gross EXPENSE category/source buckets and total.
- `GET /api/v1/reports/monthly-trend`: chronological, zero-filled months with clipped boundary periods, per-month totals and grand totals.
- `GET /api/v1/reports/top-merchants?limit=10`: EXPENSE merchant groups, stable keys, total and remainder amount/count.
- `GET /api/v1/reports/top-expenses?limit=10`: largest EXPENSE rows with IDs, amount strings, total and remainder.
- `GET /api/v1/reports/uncategorised`: pending union, overlapping review/null-category counts and magnitudes, and pending type buckets.
- `GET /api/v1/reports/period-comparison`: current/previous overviews, labelled comparison mode, monetary/percentage changes and savings-rate percentage-point change.

Example request: `/api/v1/reports/overview?from=2026-11-01&to=2026-11-30&currency=INR`.

`totals` includes income, gross `expenses`, separate refunds/transfers/reversals/unknown amounts and counts, `netSavings`, `netCashFlow`, `savingsRate`, and informational `netExpensesAfterRefunds`. Net savings is income minus gross expenses; the unlinked refund-adjusted figure never changes it. Typed review-required rows remain included; UNKNOWN is excluded. Coverage never claims complete bank/account data. Currency codes must be three letters; different currencies are never combined. Invalid ranges, currency formats or top-list limits (1–100) return HTTP 400.

Ledger drill-down adds `currency`, `merchantExact=true` (requires merchant) and `merchantMissing=true|false`; combine these with report date/type/category filters to reconcile buckets. Ordinary merchant search remains substring matching.

See [verified reporting definitions and fixture totals](REPORTING_LOGIC.md) for exact formulas, refund limitations, currency/owner scope, comparison periods, coverage and retry-independent read snapshots.

## Errors

Errors use a consistent JSON body with `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`. Invalid request bodies return `400`, missing resources return `404`, category business-rule violations return `422`, and unexpected failures return a sanitized `500` response.

## Optional category suggestion (Phase 10)

`POST /api/v1/transactions/{id}/ai-suggestion` has no request body. Returns `{status,message,suggestion}`. `SUGGESTED` includes `{categoryId,categoryName,reason,confidence}` (confidence is a decimal string); fallback statuses have null suggestion. Modes are disabled (default) and synthetic mock. Owner mismatch is 404. The endpoint never writes a category; use the existing explicit category correction flow to confirm/edit. See [provider boundaries and validation](AI_CATEGORISATION.md).

## Local data management (Phase 11)

- `GET /api/v1/data/status`: current-owner transaction/import/rule/custom-category counts and server `resetEnabled` flag.
- `GET /api/v1/data/export`: versioned current-owner ledger JSON attachment, monetary values as exact decimal strings. Optional inclusive `from`/`to` must be supplied together; whole ledger if omitted. Up to 25,000 rows; 413 requires smaller date ranges or a database backup. This is not a complete backup/restore format.
- `POST /api/v1/data/reset`: disabled by default (403). With deliberate server opt-in, accepts `{ "backupConfirmed": true, "confirmation": "DELETE MY LOCAL DATA" }`. Both are independently validated. Atomically deletes current-owner ledger, staging/import history/receipts, rules and custom categories; preserves the user, system categories, other owners and schema. Re-import after reset is possible because receipts were deleted.

All local API responses have `Cache-Control: no-store`. Origin, cross-site fetch and Host checks apply even to multipart requests. Local account mode is restricted to numeric loopback startup addresses. These are local browser protections, not real authentication. See [local release and backups](LOCAL_RELEASE.md).

## Excel XLS upload

The existing multipart `POST /api/v1/imports` accepts genuine `.xls` workbooks as well as `.csv`. Preview, column mapping, confirmation, receipts and history keep their current contracts and `CSV_IMPORT` source value. No additional persistence route is introduced. XLS dates are normalized to ISO strings; select `yyyy-MM-dd` for native date cells. Unsupported/ambiguous/encrypted workbooks return a safe 400; size violations return 413. See [XLS limits and precision rules](XLS_IMPORT.md).
