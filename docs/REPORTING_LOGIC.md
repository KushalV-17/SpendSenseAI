# Reporting logic (Phase 8)

Reports are read-only calculations over the current owner's stored transactions. The frontend/reporting UI follows in Phase 9. No AI generates numbers, no FX conversion occurs, and no new schema migration is required for these APIs.

## Core definitions

For one selected currency and an inclusive transaction-date range:

| Metric | Calculation |
| --- | --- |
| `income` | Sum of `INCOME` amounts. |
| `expenses` | Gross sum of `EXPENSE` amounts. |
| `refunds` | Sum of `REFUND` amounts, separately reported. |
| `netSavings` | Income minus gross expenses. |
| `netCashFlow` | Same recorded difference as net savings; not bank-balance reconciliation. |
| `savingsRate` | Net savings / income × 100 when income > 0; otherwise JSON null. |
| `netExpensesAfterRefunds` | Expenses minus refunds, **unlinked informational figure only**. |

`TRANSFER`, `REFUND`, `REVERSAL` and `UNKNOWN` are excluded from core income, gross expenses, net savings, cash flow and savings rate. Their positive magnitudes/counts are disclosed separately. An expense plus reversal is not automatically cancelled: the ledger has no verified original-transaction linkage. Likewise, refund credits do not silently become income or increase net savings.

The optional expenses-minus-refunds figure can be negative when refunds exceed recorded expenses or the original purchase is absent/outside the range. It is not claimed as verified net spending, and it is never deducted again from expenses when computing savings. Every overview/comparison includes a refund-adjustment notice explaining this limitation. This follows the plan's core formula rather than treating every credit as income or guessing a matching purchase.

Typed income/expense rows remain included even if they need category/type review, because the core formula sums the stored transaction type. Pending counts and warnings disclose this. UNKNOWN rows are always excluded from core totals regardless of their category/review flag. Changing a category alone never changes a type's financial contribution. There is no inference that a credit-card payment or UPI debit must be an expense; explicit ledger types govern.

Negative net savings and savings rates are preserved, not clamped. Savings here is a difference between recorded income and expenses, not an independently verified balance, investment return, or claim that all accounts have been imported.

## Precision and JSON

SQL sums stored PostgreSQL `NUMERIC` values without casting to floating point or to a narrower money precision. Java `BigDecimal` handles all money subtraction, aggregation and ratios. Amounts are exact two-decimal strings in the JSON API, including totals larger than any one `NUMERIC(18,2)` transaction. No financial arithmetic uses `double`/`float`.

Savings rates, bucket shares and percentage changes round once at the final percentage calculation to two decimal places with `HALF_UP`. Individually rounded category percentages may sum to 99.99 or 100.01; monetary bucket amounts reconcile exactly. Rates use null for a zero denominator, not zero/Infinity/NaN. Savings-rate comparison is the difference of published two-decimal rates, in **percentage points**.

See [Java BigDecimal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/math/BigDecimal.html) for the arithmetic/rounding API used by `ReportMath`.

## Dates and comparison periods

Provide both `from` and `to` (`YYYY-MM-DD`) or omit both. Omission selects the current **calendar month**, using the user's configured timezone (default Asia/Kolkata). For example, `2026-03-31T19:00Z` is April 1 in Kolkata, so the default range is April 1–30. Invalid stored timezone configuration falls back to Asia/Kolkata and adds an explicit coverage warning.

Inclusion uses `transaction_date` (SQL DATE), never creation/upload/confirmation time. Existing dates are financial calendar dates and are not shifted via UTC. Each report includes `from`, `to`, `timeZone`, inclusive start instant, exclusive next-day end instant, and inclusive calendar-day count. Instants use the configured zone's actual offset. Ranges must be ordered, within years 1900–9998, and at most 3,660 inclusive days; malformed/unpaired/oversized ranges return HTTP 400.

Monthly trend fills every calendar month in the selected range with zeros when empty. First/last months are clipped to the requested dates. Grand totals equal the sum of monthly monetary amounts/counts; a multi-month savings rate is recalculated from grand income/expenses, not averaged from monthly rates.

Previous-period comparison uses:

- Complete calendar-month ranges: the immediately preceding same number of calendar months (`PREVIOUS_CALENDAR_MONTHS`). November compares with October; February 2024's 29 days compare with January's 31 days. Full years naturally compare with the preceding 12 calendar months.
- Other custom ranges: the immediately preceding equal number of inclusive days, ending the day before `from` (`PREVIOUS_EQUAL_LENGTH_PERIOD`). November 15–30 (16 days) compares with October 30–November 14.

Previous/current ranges and day counts are both returned; periods never overlap. Monetary changes are `current - previous`; percentage change is `(current - previous) / abs(previous) × 100`, null when previous is zero. The absolute denominator makes an improvement from -100 to -50 show +50%. Percentage changes for the unlinked refund-adjusted figure retain its informational limitation.

## Currency and ownership

Every query is scoped to the current owner and one three-letter ledger currency code. Default is INR; `currency=usd` normalises to USD. Currencies are never combined or converted. `coverage.otherCurrencies` counts excluded same-owner records by currency so their omission is visible. Another owner's transactions never contribute, even if date, merchant and category labels match.

Currency codes are validated for three ASCII letters, not against an externally fetched ISO registry. The application currently creates INR records; explicit other-currency reporting also supports compatible existing ledger data without exchange-rate assumptions.

## Breakdown and top-list reconciliation

Income/expense breakdowns include all rows of that exact type, with category and source buckets. Null category IDs use an explicit `Uncategorised` bucket. Historical archived categories remain in their totals, with `archived=true`; archiving a category must not make money disappear.

Top merchants group only EXPENSE rows by database `lower(trim(merchant_normalised))`. Null/blank names form a separate `merchantKey=null` / `Unknown merchant` bucket, distinct from a real merchant literally called “Unknown merchant”. Keys are returned for exact drill-down. Case variants such as Market/market aggregate together. Top lists sort by amount descending with stable key/ID tie-breakers, accept `limit=1..100` (default 10), and disclose remainder amount/count so shown + remainder reconciles with gross expenses.

Top expenses contain only EXPENSE rows, ordered by amount descending, date descending, ID ascending. Returned amounts are decimal strings and row IDs link to ledger detail.

Ledger filters added for reconciliation:

- `currency=INR` selects that currency without mixing others.
- `merchant=market&merchantExact=true` uses the same database case-fold/trim equality as the merchant group (ordinary merchant search remains substring matching).
- `merchantMissing=true` selects the null/blank merchant bucket.
- Category drill-down uses `categoryId` or `uncategorised=true`, plus the report's `from`, `to`, currency and INCOME/EXPENSE type.

## Review and coverage metadata

`/uncategorised` is the pending-classification report. Pending is the union of `needs_review`, null category, and UNKNOWN type. Needs-review and uncategorised counts overlap and must not be added. Their amounts and the pending union amount are **positive face-value magnitudes across all transaction types**, not expense/cash-flow totals. Pending type buckets identify whether a type contributes to core income/expenses.

Coverage describes observed transactions only:

- First/last financial date and distinct transaction-day count inside the selected range/currency.
- Manual/CSV row counts and observed linked import-batch count.
- Distinct trimmed account labels (first 100 in sorted order), total label count/truncation flag, and unlabelled-row count. Labels are observations, not verified bank-account IDs.
- Excluded other-currency row counts and warnings for pending classifications, unlinked refunds/reversals, invalid timezone, or empty ranges.

`complete` is always false: observed activity does not establish that all statements, accounts or dates were supplied. A day with no transaction is not automatically labelled a missing statement day. Import confirmation timestamps/file contents are not used to fabricate date coverage. History/imported rows that were subsequently deleted do not contribute to current ledger totals or observed batch counts.

## Consistent read and query behaviour

Reporting service methods run in a read-only REPEATABLE READ transaction. All SQL aggregates/breakdowns/coverage in one response use one database snapshot, so a concurrent ledger write cannot make a category sum disagree with its grand total. Independent HTTP requests may naturally see different committed snapshots; a future dashboard should refresh its component requests together after mutations.

Calculations aggregate in SQL and fetch explicit report columns, not entire transaction histories into Java. Existing owner/date/type indexes support ranges. Top lists, account-label metadata and trend spans are bounded. Reports perform no ledger writes and do not re-run import/duplicate/category processing.

## Verified synthetic fixture

`ReportingIntegrationTest` uses these INR rows in November 2026; the values are synthetic test data, not the user's database:

| Type | Amount | Category | Review flag |
| --- | ---: | --- | --- |
| INCOME | 1000.10 | Reporting salary | false |
| INCOME | 500.20 | null | true |
| EXPENSE | 100.05 | Reporting grocery | false |
| EXPENSE | 200.10 | Reporting grocery | true |
| EXPENSE | 50.25 | null | false |
| REFUND | 20.00 | Reporting grocery | false |
| TRANSFER | 999.99 | null | false |
| REVERSAL | 15.00 | null | false |
| UNKNOWN | 77.77 | null | false |

Independent decimal calculations give:

- Income = 1000.10 + 500.20 = **1500.30**.
- Gross expenses = 100.05 + 200.10 + 50.25 = **350.40**.
- Net savings / recorded cash flow = 1500.30 - 350.40 = **1149.90**.
- Savings rate = 1149.90 / 1500.30 × 100 = **76.64%** (HALF_UP).
- Informational expenses minus refunds = 350.40 - 20.00 = **330.40**; not used for savings.
- Market + market merchant bucket = **300.15**, unknown merchant = **50.25**.
- Review flag: **2** rows, magnitude **700.30**.
- Null category: **5** rows, magnitude **1643.21**.
- Pending union: **6** rows, magnitude **1843.31** (the 500.20 income overlaps both sets).
- Overview transaction count = **9**, including separately reported excluded types. One same-owner USD expense and another owner's income are excluded from INR totals.

The fixture also includes October income 2000.00 / expenses 1000.00, so November net savings changes by **149.90 (+14.99%)** and savings rate increases **26.64 percentage points**. December contains an expense 10.00 and January is empty; zero-filled trend amounts reconcile with the selected grand total.

Additional tests cover empty/zero-income/deficit periods, orphan refund/reversal credits, leap months, partial ranges, huge exact totals, archived categories, imported transaction dates vs upload time, invalid queries, timezone fallback and exact ledger drill-downs. Two 9999999999999999.99 income rows minus a 0.03 expense produce **19999999999999999.95** net savings without losing cents.

Default `./mvnw -o clean verify` runs H2-backed tests. The PostgreSQL-only snapshot test is skipped there and runs in the isolated PostgreSQL reporting suite, which inserts a concurrent ledger row between aggregate and breakdown queries and verifies one-snapshot reconciliation.

To run that suite against a disposable PostgreSQL database, set `REPORT_TEST_DATABASE_URL`, `REPORT_TEST_USER`, `REPORT_TEST_DRIVER=org.postgresql.Driver`, `REPORT_TEST_DIALECT=org.hibernate.dialect.PostgreSQLDialect`, `REPORT_TEST_DDL=validate`, and `REPORT_TEST_FLYWAY=true`, then run `./mvnw -Dtest=ReportingIntegrationTest test`. This applies migrations and writes synthetic test rows: do not point test configuration at Neon or user data. The implementation was verified on isolated PostgreSQL 16; that server was stopped afterward.
