# Excel XLS statement imports

Use **Import statement** in the ledger/dashboard, select a `.csv` or `.xls` file, preview/map columns, review inferred types/duplicates, and explicitly confirm. A synthetic XLS sample is available in the upload dialog. Upload/mapping do not write ledger transactions. XLS uses the existing `/api/v1/imports` lifecycle, owner isolation, confirmation/idempotency and duplicate receipts; no migration is required. Historical API/class names and the `CSV_IMPORT` source value remain compatible and cover both statement formats.

## Supported workbooks

- Genuine Excel 97–2003 binary `.xls`, at most 1 MiB. MIME may be Excel, generic binary or x-excel.
- Exactly one visible populated worksheet. Additional empty worksheets are ignored; hidden populated sheets are rejected.
- Unique non-empty text headers in row 1; 2–50 columns, up to 2,000 contiguous data rows, up to 4,096 characters/cell. Empty trailing rows/cells are allowed; remove blank gaps inside the table. Staging row numbers then match worksheet row numbers.
- A plain table without merged cells, or the explicitly supported bank-report layout described below. Formula/error/boolean cells, embedded objects and detected VBA/macro streams are rejected. No formula evaluation, macros or external retrieval is performed. Encrypted/unreadable files are rejected without requesting a password.
- `.xlsx`, HTML/XML pages renamed to `.xls`, and password-protected bank exports are not supported in this increment. Export those to a supported plain CSV or unencrypted binary XLS first. No bank credentials are requested.

## Bank-report layout

A report with the ordered headers `S No.`, `Value Date`, `Transaction Date`, `Cheque Number`, `Transaction Remarks`, `Withdrawal Amount(INR)`, `Deposit Amount(INR)`, `Balance(INR)` is detected within its first 50 worksheet rows. Leading/trailing blank spacer columns and merged account-information cells above the table are supported. The account-information section is excluded from staging and samples. Header/data merges remain rejected.

The importer joins description-only continuation rows to their preceding transaction, preserves original worksheet row numbers through mapping/staging/receipts, and excludes a recognized full-width merged `Legends` section. Unexpected rows, data after the legend, extra populated columns and duplicate serials fail visibly rather than being silently dropped. Limits are 2,000 extracted transactions and 6,000 physical report rows.

The UI suggests the transaction-date/remarks/debit/credit/balance columns; users still supply an account label, inspect the mapping and explicitly confirm. Cheque numbers are not automatically treated as unique transaction references. All bank-profile directions are marked for review: a deposit can be a transfer/refund and a withdrawal can be an own-account transfer. Correct types and categories before drawing conclusions from income/spending/savings reports.

A supplied workbook of this layout was checked locally without persistence. Statement-specific validation results stay in the private chat. Its contents were not copied into fixtures, committed, sent to an AI provider or imported into Neon. Only fabricated records/layouts are used in regression tests.

## Dates and amounts

Excel date-formatted numeric cells become ISO `yyyy-MM-dd` strings without using the server's timezone. Select **yyyy-MM-dd** in mapping for these values. Text dates remain unchanged: select their actual format. Avoid mixing incompatible date formats in one date column. Excel's fictional 1900-02-29 date is rejected.

Numeric cells are decoded once to decimal text; no money calculations use floating point. Numeric values with more than 15 significant digits or magnitude at least 10,000,000,000,000 are rejected. Store large amounts and long/zero-prefixed reference IDs as **text before the original data is entered/exported**. Excel may already have rounded numeric data, and changing a rounded cell's format to text cannot restore lost digits. Numeric display masks (currency/grouping/leading-zero formatting) are not used to round or rewrite stored values. Exact text amounts follow the existing decimal-safe mapping rules and limits.

Preview every row before confirmation. Inferred debits/credits still need type review; XLS support does not infer that every debit is spending or every credit is income. Repeat uploads of the same file/mapping/account are skipped when exact receipts match. Equivalent records exported to another format remain duplicate candidates requiring an explicit decision.

## Implementation and verification

Apache POI HSSF 6.0.0 reads XLS values in the Spring Boot backend; Apache Commons CSV continues handling CSV. The browser only uploads files and renders the normalized preview. The bounded parser closes workbook/input resources and does not retain a file on disk; staging/expiry/cancellation rules are unchanged.

Tests use generated synthetic workbooks covering typed dates/numbers, exact text amounts/references, formulas/errors, multiple/hidden sheets, header problems, row/cell limits, disguised/encrypted files, HTTP upload/preview/confirmation, safe retries and cross-format duplicate review. Real browser verification covers both CSV and XLS paths against an isolated H2 backend. No live Neon data is used or modified.

Dependency references: [Apache POI releases](https://poi.apache.org/download.cgi), [HSSF component](https://poi.apache.org/components/).
