# CSV import documentation

The implementation is documented in [preview/mapping](CSV_PREVIEW.md), [confirmation, receipts and retries](CSV_IMPORTS.md), and [merchant/category rules](CATEGORISATION.md).

Use synthetic fixtures from `backend/src/test/resources/fixtures/` or the frontend sample download. Supported files are UTF-8 CSV with a header, comma delimiter, RFC4180 quoting, up to 1 MiB, 2,000 data rows, 50 columns and 4,096 characters/cell. Upload and mapping do not save transactions. Both explicit confirmation and duplicate decisions are required. Signed/debit/credit directions are inferred and flagged for review; users must distinguish transfers/refunds/reversals/unknowns before relying on reports.

Drafts expire after 30 minutes; cleanup runs every minute in bounded batches. Cancellation removes staging. Confirmed imports remove raw-row JSON but retain preview/receipt history for review and deduplication. File data is not copied into permanent local upload files by application code; multipart streams are closed and servlet temporary files are request-scoped. Keep real statements and exports outside the source tree. Reset deliberately removes receipts and therefore allows previously imported files to be imported again.

## XLS support

The same **Import statement** flow also accepts binary Excel `.xls`. See [XLS workbook requirements](XLS_IMPORT.md) for native date normalization, exact text amounts, workbook/table limits and rejected formats. The CSV pipeline and duplicate protections remain available.
