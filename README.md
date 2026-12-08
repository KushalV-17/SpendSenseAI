# SpendSense AI

SpendSense AI is a personal finance application. The backend is a Java 21 Spring Boot service, with Neon used only as its PostgreSQL database.

## Run the backend locally

1. Copy `backend/.env.example` to `backend/.env`.
2. In the Neon Console, open **Connect**. Convert its `postgresql://role:password@host/database?...` URL to `jdbc:postgresql://host/database?sslmode=require`, then put the role and password in their separate fields in `backend/.env`. Never commit this file.
3. Start the backend:

   ```sh
   cd backend
   ./mvnw spring-boot:run
   ```

The service listens on `127.0.0.1:8080` by default. `GET /health` checks the database with a read-only `SELECT 1` and returns only `UP` or `DOWN` status. The endpoint does not expose connection details. Set `SERVER_ADDRESS=0.0.0.0` only when you intentionally need the service reachable from outside this machine and have added suitable authentication and access controls.

Backend code follows package-by-layer under `backend/src/main/java/com/spendsense/backend`: controllers handle HTTP, services contain operations, repositories access the database, entities map tables, DTOs define API payloads, exceptions format errors, and enums contain fixed domain values. New packages such as `config` or `mapper` are added when the related feature needs them.

Run the backend tests with:

```sh
cd backend
./mvnw test
```

Flyway applies reviewed migrations on startup. V1 creates user ownership, transaction, and category tables and seeds 21 system categories. V2 adds one synthetic local owner for the initial transaction API; it creates no sample transactions. The existing Neon database has a legacy `service_probes` table, so `backend/.env.example` enables a one-time baseline at version 0 before applying V1; that legacy table is preserved. Keep the baseline setting for this existing database, and do not enable it for an unexpected pre-populated schema. The health check itself remains read-only. The old Node backend has been removed; Node.js is not required to run the backend.

The backend currently supports manual transaction creation, retrieval by ID, paginated listing with filters and search, update, and deletion. Authentication remains planned. Confirmed CSV imports, duplicate review and import history are implemented. A React frontend now provides the manual ledger experience. The current local owner is a development convenience and has no password or authentication flow.

See [API documentation](docs/API.md) for supported listing filters and pagination. No database migration is required for the listing endpoint.

Manual transaction CRUD and listing are implemented. Update and delete enforce current-owner scoping; see the API documentation for PUT replacement semantics.

## Run the frontend

Start the backend first, then run `npm ci` and `npm run dev` from `frontend/`. Open http://127.0.0.1:5173 to manage transactions. The Vite proxy forwards API requests to the local Spring Boot service.

See [frontend setup and verification](frontend/README.md) for test commands, browser checks, and production hosting requirements. Phase 4 implements the browser ledger, filters, forms, category selection, and confirmed deletion. Phase 5 now adds CSV upload, editable column mapping, and preview without saving transactions. See [CSV preview documentation](docs/CSV_PREVIEW.md). Phase 6 now adds durable staging, explicit confirmation, import history and duplicate protection; see [confirmed imports](docs/CSV_IMPORTS.md). Restart the backend to apply the additive V3 migration.

## Merchant/category review (Phase 7)

The ledger now has review filters, per-row category/merchant correction, optional reusable merchant rules, source/confidence metadata and manual-category protection. Only documented synthetic aliases/keywords are built in; unknown merchants remain unresolved. CSV confirmation applies the same rules to newly inserted rows. See [categorisation rules](docs/CATEGORISATION.md). Restart the backend to apply additive Flyway V4. Financial reporting APIs are implemented in Phase 8 below.

## Reporting APIs (Phase 8)

Read-only overview, category/source breakdowns, monthly trends, top merchants/expenses, pending-classification metrics and previous-period comparisons are implemented. Exact monetary JSON strings, timezone-aware periods and observed-only coverage keep calculations explainable. See [reporting definitions and verified fixtures](docs/REPORTING_LOGIC.md) and [API routes](docs/API.md). No new migration is needed for this phase; restart the backend to load the endpoints. Dashboard/charts are implemented in Phase 9 below.

## Dashboard (Phase 9)

Choose **Dashboard** in the sidebar (or open `/#dashboard`) for recorded income, gross expenses, savings, charts and previous-period comparisons. Apply a date range/currency, then select a category, merchant or monthly value to inspect the matching ledger. Negative savings and missing-income rates are preserved. Coverage is observational; importing some records does not establish a complete bank balance. Charts include exact value tables and labels. See [implementation status](docs/IMPLEMENTATION_STATUS.md).

## Optional suggestions (Phase 10)

The category review dialog can request, reject, or copy an optional suggestion before saving a manual correction. Suggestions are disabled by default. `APP_AI_MODE=mock` enables only a synthetic **Synthetic Cafe → Food & Dining** example; it makes no network calls. See [AI boundaries, validation and provider setup requirements](docs/AI_CATEGORISATION.md). No real provider or billing is configured.


## Local release (Phase 11)

The local MVP now includes **Your data** settings for exact JSON ledger export and a disabled-by-default, explicitly confirmed reset. Backend startup is restricted to numeric loopback addresses; Host/Origin checks protect local browser access. Neon remains the configured remote PostgreSQL storage, so an enabled reset would affect that database. No personal records were modified during release testing.

See the [local setup, verification and backup guide](docs/LOCAL_RELEASE.md), [architecture](docs/ARCHITECTURE.md), [test evidence](docs/VERIFICATION.md) and [implementation status](docs/IMPLEMENTATION_STATUS.md). Optional external AI and authenticated public hosting remain unconfigured; [deployment prerequisites](docs/DEPLOYMENT.md) explain what remains for a remote release.


## TypeScript frontend structure

The frontend now uses strict TypeScript, feature-based folders, shared UI/API utilities and colocated tests. `npm --prefix frontend run build` includes type checking. See the [frontend structure and contribution guide](frontend/README.md) for folder ownership, formatting and verification commands.

## Excel XLS statements

**Import statement** supports CSV and genuine binary `.xls` uploads through preview, mapping and explicit confirmation. Download a synthetic XLS sample from the dialog. See [XLS limits, dates and precision](docs/XLS_IMPORT.md); `.xlsx` and HTML files renamed to `.xls` are not supported in this increment.
