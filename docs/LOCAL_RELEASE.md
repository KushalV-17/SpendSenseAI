# Local MVP release

SpendSense runs as a loopback-only frontend/backend with the configured PostgreSQL database. **The existing database is Neon-hosted**: local-only refers to application access, not to where ledger rows are stored. No data is sent to an AI provider. Authentication-free local ownership must never be exposed through a tunnel, reverse proxy, port forwarding, public Vite host or remote deployment.

## Start

Requirements: JDK 21, Node/npm matching the committed lockfile, and a PostgreSQL connection. Use the Maven wrapper; no global Maven is required. Existing dependencies are retained, with no unrelated upgrade in this release.

1. Copy `backend/.env.example` to `backend/.env`, then supply JDBC URL/role/password privately. Keep SSL enabled for Neon. Existing Flyway V1–V4 are unchanged by Phases 9–11; do not drop/recreate the existing database. Use a direct/unpooled connection for migrations and backups. Only PostgreSQL is used from Neon.
2. From `backend/`, run `./mvnw spring-boot:run`. It reads `.env` relative to this working directory. Default `SERVER_ADDRESS=127.0.0.1` and `PORT=8080`. Startup rejects non-numeric-loopback addresses in local-owner mode.
3. From `frontend/`, run `npm ci` then `npm run dev`. Open `http://127.0.0.1:5173`. Vite proxies `/api` to the backend. Dashboard is in the sidebar or `/#dashboard`.
4. If 8080 is occupied, inspect the process before stopping anything. Alternatively choose a free backend port (`PORT=8081 ./mvnw spring-boot:run`) and set `VITE_BACKEND_URL=http://127.0.0.1:8081 npm run dev` in the frontend. Do not terminate unrelated processes.

`APP_AI_MODE=disabled` and `APP_ALLOW_DATA_RESET=false` are the defaults. No paid service is needed. The mock suggestion mode is documented separately.

## Verification

From the repository root:

```sh
./backend/mvnw -f backend/pom.xml clean verify
npm --prefix frontend ci
npm --prefix frontend run typecheck
npm --prefix frontend run format:check
npm --prefix frontend test
npm --prefix frontend run build
PLAYWRIGHT_CHANNEL=chrome npm --prefix frontend run test:e2e
```

The browser suite uses synthetic intercepted API fixtures at desktop and mobile widths. Install a supported Playwright browser if Chrome is absent. The optional real integration journey starts an isolated H2 Spring Boot server on a random loopback port and a separate frontend on 15173; it never reads Neon credentials or modifies Neon:

```sh
RUN_BROWSER_JOURNEY=true ./backend/mvnw -f backend/pom.xml -Dtest=LocalBrowserJourneyTest test
```

Do not run two browser suites against the same frontend port simultaneously. The real journey needs Node/npm and Chrome available to Maven's child process. It verifies manual entry → CSV preview/confirm → category correction → reports → exact JSON export → reset **only of its in-memory test database**. Its reset does not demonstrate restoration of a personal database.

## Export and backup

**Your data → Download ledger JSON** exports only the current owner's transactions, with exact monetary strings and recorded currencies. Optional dates narrow the export; the server caps a download at 25,000 records and fails explicitly instead of truncating. The export contains descriptions/account labels/notes and should be stored privately outside the repository. It is **not** a full backup or a one-click restore/import format. Rules, custom category definitions and import receipts require a database backup.

Before any intentional destructive action, back up the configured PostgreSQL database using `pg_dump` in custom format and a direct/unpooled SSL connection. Set host/database/role through PostgreSQL environment variables and use a private password file or interactive password prompt; do not put passwords in commands or source. Write backups outside the repository with restrictive permissions. Example with `PGHOST`, `PGDATABASE`, `PGUSER`, `PGSSLMODE=require` already set privately:

```sh
umask 077
pg_dump --format=custom --file=/private/path/spendsense-before-reset.dump
pg_restore --list /private/path/spendsense-before-reset.dump
```

A list check alone does not prove restoration. Restore into a **separate empty test database/Neon branch**, verify migrations/tables/record counts/report totals, then keep the backup. Never use `--clean` or restore into the live database as a test. Neon instant restore/retention depends on your chosen account configuration; do not rely on unverified history in place of a backup. Stop application writes while taking a release snapshot if you need a fixed acceptance dataset.

## Intentional reset

No reset is run automatically. The API stays disabled unless you deliberately restart with `APP_ALLOW_DATA_RESET=true`. Back up and verify restoration first. In **Your data**, inspect the scope/counts, confirm the backup checkbox and type `DELETE MY LOCAL DATA` exactly. The server independently validates opt-in, backup flag and phrase.

Reset atomically removes the current owner's transactions, merchant rules, import staging/receipts/history and custom categories. The local user, other owners, system categories, legacy tables and Flyway history remain. After deleting receipts, a previously imported file can be imported again. Reset uses the same owner lock as ledger writes/import confirmation. A database failure rolls back the entire reset. Disable the flag again after use. **If configured for Neon, reset deletes rows there, not merely browser state.** This workflow was tested only with isolated synthetic databases during development.

## Privacy and operational boundaries

- Backend access checks reject non-loopback Host, cross-site fetches and untrusted Origin values; allowed frontend origins are loopback HTTP on 5173 and same-origin backend HTTP. Keep the frontend on this port for normal operation.
- API responses are `no-store`; frames and MIME sniffing are blocked. Sensitive exception bodies/SQL row dumps are not logged by the application error handler or JDBC error logger. Do not enable SQL bind/body/debug logging on real statements.
- CSV limits: 1 MiB, 2,000 rows, 50 columns, UTF-8, 4,096 characters/cell. Streams close immediately. Servlet multipart temporary files are request-scoped. Drafts expire after 30 minutes with scheduled cleanup; cancellation removes staging rows; confirmation removes raw-row JSON and keeps deduplication receipts/preview history.
- The UI uses system font fallbacks; no remote font requests are needed.
- Secrets remain only in ignored environment files. Browser source contains no backend API key. No real bank fixture is committed. Local account mode is a development convenience, not multi-user authentication.
- Same-machine processes can still call the local API. The Origin guard is not authentication against another local user/process. Protect the machine and database credentials.
- Each report is internally consistent; separate dashboard requests can observe concurrent changes. Refresh after edits. Coverage never proves completeness. No FX conversion or verified refund/reversal linkage exists.
- No public deployment has occurred. Authentication, HTTPS, hosting choice/budget, per-user sessions/CSRF, secret manager, remote backups and restore tests must be completed before a remote release. See [deployment readiness](DEPLOYMENT.md).
