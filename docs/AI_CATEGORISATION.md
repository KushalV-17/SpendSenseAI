# Optional categorisation suggestions (Phase 10)

Deterministic rules and manual corrections remain the normal path. No external AI provider or API key is configured. `APP_AI_MODE=disabled` is the default; `mock` enables a deliberately synthetic adapter that recognises only **Synthetic Cafe** and suggests an available **Food & Dining** category for an expense. This is a test scaffold, not a claim of model intelligence. Any other mode fails startup rather than silently enabling a network service.

`POST /api/v1/transactions/{id}/ai-suggestion` returns status/message and an optional suggestion. Ownership is checked before all responses. Manually confirmed categories are protected. UNKNOWN/transfers/refunds/reversals must be reviewed manually. The endpoint is read-only: even a valid suggestion never changes transactions or reusable rules.

The review dialog offers explicit request, reject and copy-to-form actions. Copying a suggestion does not save it. **Save correction** is the separate user confirmation and uses the existing owner-scoped category correction API. Users can edit the selected category before saving. The saved category is MANUAL/protected because a person confirmed it.

## Provider boundary

The provider receives only a bounded, sanitised merchant and compatible available category IDs/names. No transaction/user ID, amount, account label, bank reference, balance, notes, raw description or full statement row is present in its input type. Tokens containing digits/@ and unsupported punctuation are removed; at most eight short letter-only words remain. Missing safe context returns a manual-review fallback. This is conservative input minimisation, not a general guarantee of anonymising every possible merchant name. External integration requires a separate privacy review and user choice.

The exact JSON response has four fields: `categoryId`, `categoryName`, `reason`, numeric `confidence`. Unknown/incompatible categories, mismatched names, extra fields, wrong types, duplicate keys, trailing JSON, malformed/oversized output, empty/long/control-character reasons and confidence outside 0–1 are rejected. Reasons are displayed as escaped text, never HTML.

At most two provider tasks run concurrently; the queue holds eight. Calls have a 50–5000 ms configured deadline (default 1000 ms), no automatic retries, cancellation on timeout and a generic unavailable response on failure/overload. A provider that ignores interruption cannot create unlimited threads. Usage logs contain only outcome and elapsed milliseconds, without prompts, merchant text, transaction IDs, credentials, exception messages or provider output. Future network adapters must also enforce transport deadlines.

## Deferred by design

A paid/real provider adapter requires the user's provider choice, backend secret setup and budget. There are no paid calls in tests or normal operation. AI-generated monthly narrative is optional and deferred; all financial calculations remain deterministic reporting code. Phase 10 completes the provider-independent part of the roadmap.
