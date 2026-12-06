# Deterministic categorisation (Phase 7)

SpendSense now normalises merchants separately from the original description and applies deterministic category rules. This phase makes no LLM or external merchant-lookup calls. System examples intentionally use fake merchant names; unrelated real-world merchants remain unresolved until a user teaches a rule.

## Precedence and metadata

1. A manually confirmed, non-null category is protected unless a re-evaluation explicitly sets `overrideManual=true`.
2. A saved current-owner rule matching the original merchant key and exact transaction type takes priority over system defaults.
3. An exact synthetic merchant alias applies its documented category, only for the alias's income/expense type.
4. A safe, anchored synthetic keyword rule can suggest a category and keep the transaction in review.
5. Otherwise category is null, source is `UNRESOLVED`, confidence is null, and `needsReview=true`.

| Source | Confidence | Review state |
| --- | --- | --- |
| `MANUAL` | 1.000 | No review unless transaction type is `UNKNOWN`. |
| `USER_RULE` | 1.000 | No review unless transaction type is `UNKNOWN`. |
| `MERCHANT_RULE` | 0.950 | Exact fake alias; no review. |
| `KEYWORD_RULE` | 0.800 | Remains review-required. |
| `UNRESOLVED` | null | Remains review-required. |

Confidence is a documented rule strength, not a statistically calibrated probability. Categorisation never changes amount, currency or transaction type. A refund/transfer/reversal is never converted into income/expense by narration text, UPI DR/CR markers or a category rule. User rules are scoped to exact transaction type, including refunds/transfers when explicitly taught.

Inactive, foreign-owned or incompatible categories are never applied. A saved rule whose category becomes unavailable leaves future matches unresolved instead of falling through to a system default. Existing manual choices are retained until explicitly edited or unlocked.

## Merchant normalisation

The original description is stored as supplied, including leading/trailing spaces and multiline CSV cells. CSV previews still trim values for validation/display; confirmation reads the original description cell from staging before clearing raw staging arrays. Receipt fingerprints continue using the existing normalised description identity, so category/merchant corrections do not change duplicate protection.

Merchant display/key normalisation uses Unicode NFKC, whitespace collapse and case-insensitive keys. An explicitly supplied merchant is used before automatic extraction. Documented synthetic UPI formats are:

```text
UPI/DR/123456789012/SYNTH GROCER/fake@bank/note
UPI/CR/FAKE12345/Unknown Seller/fake@bank
UPI/P2M/FAKE12345/SYNTH CAFE/fake@bank
UPI/P2P/FAKE12345/Unknown Person/fake@bank
UPI/123456789012/SYNTH GROCER/fake@bank
```

The slash-delimited reference segment must have at least six alphanumeric/hyphen characters; merchant is the following non-empty segment (up to 255 characters). Reference IDs and VPAs are not treated as merchants. Unsupported narration structures and excessively long merchants remain unresolved. The parser does not claim to recognise every Indian bank format.

`merchant_match_key` retains the established observed matching identity separately from corrected display text. Corrections preserve this key; raw narration is consulted only when no key has been established. This also protects an explicitly supplied merchant that differs from the narration. Generated keys are length-checked after Unicode case folding; overlong keys remain unresolved and are not persisted or saved as rules. When a user turns `ODD SHOP NAME` into `Friendly Grocer` and saves a rule, a later UPI narration containing `ODD SHOP NAME` receives `Friendly Grocer` and the saved category. Re-editing that rule updates the same original key. Updating notes/account fields preserves this identity; changing the description re-detects it. For plain descriptions without a detected merchant, the supplied merchant provides the match identity.

## Exact synthetic aliases

Names are matched exactly after normalisation. The canonical display name is also an alias.

| Variants | Canonical merchant | Type | Category |
| --- | --- | --- | --- |
| `synth grocer`, `synthgrocer` | Synthetic Grocer | EXPENSE | Groceries |
| `synth cafe`, `synthcafe` | Synthetic Cafe | EXPENSE | Food & Dining |
| `synth rides`, `synthrides` | Synthetic Rides | EXPENSE | Transportation |
| `synth books`, `synthbooks` | Synthetic Books | EXPENSE | Shopping |
| `synth payroll`, `synthpayroll` | Synthetic Payroll | INCOME | Salary |

The target must exist as an active system-default category. Substring variants such as `SYNTH GROCER CASHBACK` do not match an exact alias. Unknown merchants receive no guessed category.

## Safe keyword examples

Only an entire description starting with one of these phrases (followed by whitespace or end of string), case-insensitively, qualifies:

- `SYNTHETIC SALARY` → Salary, INCOME only.
- `SYNTHETIC RENT` → Rent & Housing, EXPENSE only.
- `SYNTHETIC UTILITY` → Bills & Utilities, EXPENSE only.

These suggestions retain review status. Common words such as “rent” or “coffee” in arbitrary real descriptions are not sufficient.

## Correction and reusable-rule workflow

Use **Needs review only** or **Uncategorised only** above transaction history, then choose **Review** on a row. The dialog shows the original description, source/confidence and manual protection. Correct merchant/category and optionally select **Save a reusable rule**. Saving a rule and the current manual correction are one transaction; invalid input never saves only half of the change.

A reusable rule stores original merchant key, corrected display, exact transaction type and category for the current owner. The key is unique per owner/type; a new correction updates an existing rule. The current transaction becomes `MANUAL`; later matches become `USER_RULE`. Limit: 200 saved rules per owner. Saving requires a usable merchant and category; leaving category unresolved cannot create a rule.

**Merchant rules** lists original matches, corrected names and categories. Removal requires confirmation and affects future/re-evaluated transactions, not the stored categories on existing ledger rows. Existing rules can be changed by reviewing a matching transaction and saving its new correction. There is no automatic bulk rewrite.

**Re-run automatic rules** leaves manual categories protected by default. The review dialog has an explicit checkbox allowing replacement. If allowed and no rule resolves the row, its category is cleared and it returns to review. Clearing a category via correction explicitly leaves it unresolved; it is not a non-null manual lock.

Automatic rules run on new transactions, uncategorised PUT replacements, explicit re-evaluation, and newly inserted CSV rows. A supplied non-null category on create/PUT is a manual choice. A PUT remains an explicit editable-field replacement; it can intentionally change the original description. Existing rows are not automatically recategorised by startup or migration.

## API

- `POST /api/v1/transactions/{id}/category`: body `{ "categoryId": "uuid-or-null", "merchant": "Corrected display", "saveRule": true }`. Returns updated transaction. Merchant is optional/max 255 characters; omission preserves the current merchant for normalisation. The category must be active and current-owner/system accessible and compatible with income/expense types. Other-owner transactions/categories return 404; archived/incompatible targets or invalid rule requests return 422.
- `POST /api/v1/transactions/{id}/recategorise`: optional body `{ "overrideManual": false }`; defaults false. Returns updated transaction. Explicit true authorises replacing a manual category.
- `GET /api/v1/merchant-rules`: bounded current-owner list with `id`, corrected `merchant`, `matchMerchant`, `type`, `categoryId`, `categoryName`.
- `DELETE /api/v1/merchant-rules/{id}`: current-owner rule removal, HTTP 204. Missing/foreign-owned rules return 404.
- Transaction responses add `categorisationConfidence` and `manualLocked`; `categorisationSource` and `needsReview` remain available.
- Listing adds `uncategorised=true|false`. Filters combine with AND; contradictory category-ID/uncategorised filters return no matches. The quick unresolved filter clears the category ID automatically.

All mutation endpoints enforce ownership. Row locks serialise transaction mutations; correction/re-evaluation and rule saves also take the same owner lock used by CSV confirmation so a batch observes a stable set of user rules. CSV prepares rules once per batch instead of loading rules for every row.

## Migration and verification

Flyway V4 adds the owner/type/merchant-key-unique `merchant_rules` table and `transactions.merchant_match_key`. It fills missing confidence with 1.000 for existing non-null manual selections, without changing their categories, sources or descriptions. No category or real merchant data is seeded, and no historical auto-classification runs during migration.

Tests cover fake UPI variants, Unicode normalisation, exact vs broad matches, rule precedence, unknown/type-mismatched merchants, archived targets, owner/type scope, corrected-name learning, raw description retention in manual/CSV flows, review filters and concurrent manual protection. PostgreSQL checks apply V4 against the existing isolated V1–V3 schema and verify legacy data/probes remain intact. Browser tests use synthetic API responses at desktop/mobile widths; persistence tests use H2 and isolated PostgreSQL. No Neon data is used or changed by the test suite.
