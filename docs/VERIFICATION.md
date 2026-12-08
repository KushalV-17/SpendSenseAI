# Release verification evidence

All new fixtures are synthetic. No live Neon data was changed, exported or reset. Ports 8080 and the user's running backend were not touched.

## Phase 9

29 frontend unit/component tests passed; production build passed; 10 Playwright scenarios passed across Chrome desktop/mobile, including exact dashboard labels/category totals/month totals, ledger drill-down scope and viewport overflow checks. Synthetic screenshots were inspected.

## Phase 10

Backend clean verify: 88 tests, 87 passed and one PostgreSQL-only skip. New tests cover strict output schema, incompatible/unknown categories, malformed/duplicate/trailing JSON, deadlines, failures, safe input, ownership, manual protection and no automatic mutation. Frontend: 31 tests, production build and 10 browser regressions passed. No paid calls or API keys were used.

## Phase 11

Final verification results are recorded in IMPLEMENTATION_STATUS.md after completion. The suite adds exact JSON export/ownership/date checks, opt-in reset and validation, reset rollback, cross-site/rebinding denial, numeric-loopback configuration, and a service-level manual → CSV → report → export journey. A separate real Chrome journey exercises the frontend against Spring Boot and an in-memory H2 database, including deliberate test-only reset; it is opt-in and closes the test server after completion.

PostgreSQL 16 verification on the temporary loopback cluster passed 19/19 reporting/release tests. These include real Flyway V1–V4 validation, concurrent report snapshot consistency, owner-scoped export/reset/rollback and a 10,000-row synthetic reporting benchmark. The cluster was not Neon and contains only prior/current synthetic fixtures.

The benchmark generated 2,000 income records of 100.01 and 8,000 expense records of 10.01. Independently expected totals: income 200020.00, expenses 80080.00, net savings 119940.00. After one warm-up, 20 overview requests produced median 5 ms, p95 5 ms and maximum 6 ms on this local PostgreSQL run. Every request asserted exact totals/counts. This is a small serial local check, **not** a claim of production throughput, Neon latency or concurrent-user capacity.

Reproduce with an explicitly disposable PostgreSQL database configured through `RELEASE_TEST_DATABASE_URL`, `RELEASE_TEST_DRIVER=org.postgresql.Driver`, `RELEASE_TEST_USER`, `RELEASE_TEST_DIALECT=org.hibernate.dialect.PostgreSQLDialect`, `RELEASE_TEST_DDL=validate`, `RELEASE_TEST_FLYWAY=true`, and `RUN_LOAD_TEST=true`, then run the Maven wrapper with `-Dtest=LocalReleaseIntegrationTest test`. Tests create and deliberately delete synthetic owner data. Never point these test variables at a personal/production database.

The PR review found an alternate-path bypass in the initial raw-URI prefix guard. A synthetic regression reproduced HTTP 200 for an untrusted-origin `/api;ignored/v1/data/export` request. The guard now checks every request, including alternate API/actuator paths; the new denial regression passes in both H2 and PostgreSQL.

## Acceptance that remains human or optional

The owner should run the normal local app, inspect a synthetic CSV, compare a chosen period against the ledger and accept the product behavior. A real personal-database backup/restore drill, real-provider evaluation and authenticated remote hosting are not claimed. Each needs the owner's environment/service choices. No financial-completeness claim is made from partial imported records.


## TypeScript frontend restructure

Strict TypeScript covers application, unit/browser tests, fixtures and tooling configuration. Production build runs type checking first. Formatting check, build, 35 unit/component tests and 10 desktop/mobile browser scenarios passed; the separate real Spring Boot/H2 browser journey also passed. Two real-backend project entries remain intentionally skipped in fixture-only mode. Money precision, filter/pagination and import/review/report/export/reset behavior are covered by existing tests. No backend runtime change or live Neon access was required.

## XLS bank-report support

Backend verification: 112 tests run, 109 passed, zero failures/errors, three pre-existing opt-in skips. New tests cover XLS dates/numbers/text precision, unsupported/encrypted/disguised workbooks, table bounds, bank metadata/header/legend extraction, continued remarks, original physical row numbers through persistence, idempotent confirmation, repeated XLS uploads and cross-format duplicate review. No new SQL/schema change was made.

Frontend: 38 tests, strict production build, formatting check and 10 desktop/mobile fixture scenarios passed. Four real-backend entries are skipped in fixture mode. The separate desktop real-backend run covers both CSV and XLS against a disposable Spring Boot/H2 database. XLS uses a synthetic bank-report fixture and asserts automatic column suggestions, continuation preservation, two inserted records, zero inserted/two skipped on repeat, and independently expected savings of 374.75 with a 74.95% rate. A running normal frontend does not need stopping for this test: its separate port uses Vite's dev-process lock bypass only in explicit real-backend test mode.

The owner-supplied workbook was verified in a read-only parser/mapper invocation; only layout/count information was inspected for implementation. No real records were persisted or used as a committed regression fixture.
