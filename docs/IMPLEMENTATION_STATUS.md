# Implementation status

The roadmap is implemented serially in one branch and pull request per phase. Only automated or reproducible verification is recorded here; product acceptance remains with the owner.

## Phases 1–8: merged

Spring Boot/Java 21, Neon PostgreSQL connection, owner-scoped ledger CRUD/filtering, React ledger, CSV preview/staging/idempotent confirmation, merchant/category rules and exact reporting APIs are implemented. Phase 8 validation: Maven clean verify ran 78 tests (77 passed, one PostgreSQL-only skip); separate PostgreSQL reporting run passed all 12 tests including concurrent snapshot consistency. No live Neon data was modified during that verification.

## Phase 9: dashboard

Implemented summary cards, calendar/date presets, currency selection, category and monthly bar charts with exact value labels, top merchants/expenses, recent records, overlapping review counts, coverage warnings and explicit previous-period comparisons. Category, merchant, month and review actions open the scoped ledger. Money calculations use BigInt minor units; only bounded chart geometry converts to Number. No demo records are injected into normal operation.

Verified: frontend unit suite 29/29 passed; production build passed; Chrome Playwright suite 10/10 passed across desktop and mobile, including dashboard totals, scope drill-down and no horizontal viewport overflow. Browser screenshots inspected at both sizes. Dashboard fixtures contain synthetic data only. Separate HTTP reports can observe concurrent commits between requests; each individual backend report has a repeatable-read snapshot. Charts expose their own exact totals. A refresh after ledger mutations reloads the dashboard.

## Phase 10: optional suggestion scaffold

Implemented disabled-by-default provider interface and synthetic mock, strict four-field JSON/category validation, bounded executor/deadline/failure fallback, sanitised merchant-only context and metadata-only usage logs. Suggestions never mutate the ledger. Review UI supports reject/copy/edit and separate explicit saving; manual confirmations stay protected.

Verified: backend clean verify passed 88 tests (87 passed, one PostgreSQL-only skip); 31 frontend tests passed; production build passed; all 10 existing desktop/mobile browser scenarios passed. Unit/HTTP checks cover malformed/unknown output, timeout/failure, minimised input, ownership and no writes until explicit confirmation. No paid calls, credentials or real provider were used. Real adapter and optional narrative remain deferred until provider/budget choice.

## Phase 11: verified local release

Implemented owner-scoped exact JSON ledger export with explicit download limits; opt-in transactional reset with backup/typed confirmation and rollback; shared owner locking for ledger mutations; numeric-loopback startup restriction; local Host/Origin/fetch-site checks and no-store headers. Removed remote font requests, reviewed CSV limits/retention/logging, and documented startup, private backups/restoration, privacy and remote-deployment prerequisites. No new migration or real-data reset was performed. PR review identified a matrix-parameter path bypass in the initial guard; it was reproduced (200 instead of 403), fixed by checking every request, and verified with a regression test.

Final evidence:

- Backend clean verify: 99 tests, 96 passed, zero failures/errors, three opt-in skips (PostgreSQL snapshot, synthetic load, real browser journey).
- Separate PostgreSQL 16 run: all 19 reporting/release/load tests passed, including the snapshot and synthetic load checks. Temporary cluster stopped afterward.
- Separate real Chrome to Spring Boot/H2 journey: passed manual entry, CSV confirmation, category review, reports, JSON download and reset of isolated test data. Test server closed afterward.
- Frontend unit/component suite: 35 tests passed; production build passed.
- Browser regression: 10 desktop/mobile scenarios passed; the two real-backend project entries are deliberately skipped in fixture mode and covered by the separate real journey on desktop.
- Credential-pattern scan found only the documented placeholder JDBC example; no tracked ignored secret/build paths. Application logs include failure class/outcome metadata without record payloads.
- 10,000 synthetic PostgreSQL rows: exact expected totals verified over 20 warmed overview runs; median 5 ms, p95 5 ms, max 6 ms. This is a local serial check, not a production capacity claim.

The local MVP implementation and automated acceptance are complete. Owner hands-on acceptance and a real database backup/restore drill remain owner actions. Data export is not a full database backup. See [verification](VERIFICATION.md) and [local release](LOCAL_RELEASE.md) for scope and reproduction.

## Optional Phase 12: deferred, not deployed

Architecture/release documentation and synthetic portfolio screenshots are available. Public hosting, real authentication, HTTPS/secrets, remote backup drills and production acceptance are not implemented or claimed. The owner explicitly chose to keep the completed MVP local and AI disabled. A real AI adapter also awaits provider/budget selection. The current build intentionally cannot expose local-account mode on a public bind address. Future SMS/bank/payment/investment features are outside this MVP.

Local account mode is unauthenticated and must stay bound to loopback. Neon remains PostgreSQL only. Do not run destructive reset operations on the existing database during development.


## Frontend TypeScript restructure: verified

Converted all application components/helpers, unit/browser tests, fixtures and Vite/Playwright configuration to TypeScript. Added strict compiler checks to the production build, typed API contracts and component/form/async state, pinned formatter/settings, and feature-based folders. Shared HTTP/money/date/type/UI boundaries are separated; Modal is reusable; the transaction ledger owns filtering/pagination/listing and typed transaction requests. App composes workspace features and modal callbacks. No runtime state/router library was added.

Verification: strict type checking, formatting check, production build and all 35 unit/component tests passed. All 10 desktop/mobile browser scenarios passed (two real-backend fixture-mode entries intentionally skipped). The separate real Chrome to Spring Boot/H2 journey passed after extraction, including exact exports and test-only reset. No remaining JavaScript/JSX source, explicit any or TypeScript suppression directives were found in application/tests. No synthetic report fixtures appear in the production bundle. Dependency install audit reported zero vulnerabilities. Backend application/schema/Neon data were unchanged; the backend browser harness only changed the renamed scenario path from .js to .ts.

See [frontend structure and contribution guide](../frontend/README.md) for folder ownership and commands.

## XLS bank statement imports

Added bounded Apache POI HSSF 6.0.0 support for genuine binary `.xls` alongside CSV in the existing preview/map/confirm/history flow. Supports plain tables and an explicit bank-report layout with a metadata preamble, spacer columns, wrapped narration and a merged legend. Account-information rows are excluded; original worksheet row numbers survive staging/mapping/receipts. The frontend suggests known bank columns but requires an account label, visible mapping review and explicit confirmation. Bank debit/credit directions are flagged for classification review. Exact text money is preserved; unsafe numeric precision, ambiguous layouts, formulas and encrypted/disguised files are rejected. No database migration or source-enum change.

Verification: backend clean verify ran 112 tests (109 passed, three existing opt-in skips); 38 frontend tests, strict build and formatting check passed; 10 desktop/mobile fixture scenarios passed with four real-backend entries intentionally skipped. The separate real Chrome/Spring Boot/H2 run passed both CSV and synthetic bank-report XLS scenarios, including mapping suggestions, wrapped descriptions, repeated upload skipping and exact report totals. Tests use fabricated workbooks only.

A supplied bank report was inspected locally/read-only to verify format support. Statement-specific validation results stay in the private chat. No real account/transaction content was copied into fixtures, committed, sent to an AI provider or written to Neon. The user's running services were left running; the isolated Vite test instance used port 15173 and only bypassed Vite's single-project dev lock, with its own disposable backend/database. AI remains disabled. See [XLS requirements](XLS_IMPORT.md).
