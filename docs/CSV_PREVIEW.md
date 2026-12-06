# CSV upload and preview (Phase 5)

Open **Preview CSV** above the transaction ledger. Download the synthetic example in the upload dialog or use `backend/src/test/resources/fixtures/synthetic-bank.csv`. The example intentionally includes an invalid date, a duplicate candidate, conflicting debit/credit values, quoted commas, and a multiline description.

1. Select a UTF-8 CSV and upload it.
2. Inspect the original sample, then map date and description.
3. Select debit/credit columns **or** one signed amount column. Optionally map balance and reference.
4. Choose the explicit date format and select **Validate mapping**.
5. Inspect counts and per-row messages. Filter results by status; previews paginate at 50 rows in the browser.
6. Change mappings and validate again, or cancel to discard the session.

Nothing in this flow inserts or updates transactions, categories, or import-batch tables. There is no confirm endpoint or save button in Phase 5. Phase 6 will add confirmed import persistence, retries and ledger duplicate protection.

## Limits and storage

- File extension must be `.csv`; accepted MIME types are `text/csv`, `application/csv`, `text/plain`, `application/vnd.ms-excel`, and `application/octet-stream` (or omitted). Content must independently pass UTF-8/CSV validation.
- At most 1 MiB per file, 2 MiB per multipart request, 2,000 data records, 50 columns, and 4,096 characters per cell.
- Comma-delimited RFC 4180 parser via Apache Commons CSV 1.14.1, with correctly quoted commas, escaped quotes, multiline fields, CRLF/LF, and optional UTF-8 BOM. Empty lines are skipped.
- Headers must be unique, non-empty, trimmed, and contain at least two columns. Unequal record widths and malformed quoting reject the file. Control characters other than tab/newline/carriage return are rejected.
- Previews are held only in backend process memory: maximum 5 sessions per owner and 20 globally. Upload returns 429 when capacity is full.
- Sessions expire 30 minutes after upload (remapping does not extend expiry). Scheduled cleanup runs every minute; expired sessions are also removed before access. Restarting the backend clears all previews. Multi-instance/shared storage is not implemented.
- Every session endpoint checks current-owner identity and returns 404 for missing, cancelled, expired or other-owner sessions. Uploaded text is displayed as text, never HTML or spreadsheet formulas. Files are not written to disk or object storage.

## Formats and classification

Dates are parsed strictly using `yyyy-MM-dd`, `dd/MM/yyyy`, `dd-MM-yyyy`, `dd/MM/yy`, or `dd-MM-yy`. Two-digit years mean 2000–2099. Invalid calendar dates are row errors; no date-format guessing is performed.

Amounts use a decimal point and at most 2 decimal places, with up to 16 whole digits. Examples: `1250.50`, `1,250.50`, `1,23,456.78`, `INR 1250.50`, `Rs. 1250.50`, `₹1250.50`, `-1250.50`, `INR (1250.50)`. Grouped numbers must be quoted in CSV. Western and Indian grouping are checked before commas are removed. Scientific notation, malformed grouping, excessive precision and oversized values are rejected. Balances may be negative, zero or positive; amounts cannot be zero.

Debit/credit columns must contain non-negative numbers; an empty string or `-` means no movement. A row must have one positive debit or credit, not both. Debit maps to `EXPENSE`, credit to `INCOME`. Signed amounts map negative to `EXPENSE` and positive to `INCOME`, and always receive `NEEDS_REVIEW` because sign alone cannot identify refunds/transfers.

Row statuses and summary counts are mutually exclusive:

- `VALID`: structurally valid debit/credit row. This does not mean categorised or confirmed for import.
- `INVALID`: required values, dates, money, balance, or debit/credit combinations failed validation; messages explain why.
- `DUPLICATE_CANDIDATE`: repeats an earlier valid row's date, absolute amount, type, and description (case/whitespace normalised) in this file. Only later occurrences are flagged; reference/balance are not identity keys. These may be legitimate repeated transactions, so nothing is automatically dropped.
- `NEEDS_REVIEW`: a valid signed-amount row whose type was inferred. Duplicate-candidate status takes priority for repeated valid rows.

Existing ledger records are **not** scanned for duplicates in this phase. That protection belongs to Phase 6. All amount calculations use `BigDecimal`; the browser preserves amount and balance decimal precision. Record numbers include the header as record 1 and are logical CSV records, which may span multiple physical lines.

## Verification

Backend unit/integration tests cover quote and BOM handling, malformed files, limits, grouping, strict dates, per-row validation, duplicates, mapping rules, owner isolation, cancellation, expiration/capacity and unchanged transaction counts after upload/remapping. Frontend component tests cover upload validation, mapping, errors, row messages and cancellation. Playwright tests cover the preview UI at desktop/mobile widths using synthetic API responses; backend tests use H2. No live bank statements or Neon writes are needed for these checks.
