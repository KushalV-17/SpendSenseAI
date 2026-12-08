# SpendSense frontend

React + TypeScript + Vite application for the local SpendSense MVP. Spring Boot remains the backend and Neon is used only for PostgreSQL. AI is disabled by default. Node 24 is the supported development baseline; Node tooling only builds and serves the frontend.

## Run

Start Spring Boot on `127.0.0.1:8080`, then:

```sh
cd frontend
npm ci
npm run dev
```

Open `http://127.0.0.1:5173`. The Vite proxy forwards `/api` to Spring Boot. For another backend port, set `VITE_BACKEND_URL=http://127.0.0.1:8081` when starting Vite. `VITE_PORT` is available for isolated test servers. Do not put database credentials or AI keys into any frontend variable.

The local account is not authenticated. Keep both servers on loopback. Mutations affect the configured database, including Neon if configured. See [local release and backups](../docs/LOCAL_RELEASE.md).

## Folder structure

```text
frontend/
├── src/
│   ├── main.tsx                  # DOM entry and application styles
│   ├── app/
│   │   ├── App.tsx               # Workspace navigation and feature composition
│   │   ├── App.test.tsx
│   │   └── styles.css            # Existing application-wide theme/layout
│   ├── features/
│   │   ├── transactions/
│   │   │   ├── components/       # Ledger/filter/pagination, form, review, rules, tests
│   │   │   ├── lib/              # Exact decimal form serialization and filter defaults
│   │   │   ├── api.ts            # Typed ledger CRUD/list and category requests
│   │   │   └── constants.ts      # Supported transaction types
│   │   ├── imports/
│   │   │   ├── components/       # CSV flow, import history, colocated tests
│   │   │   └── types.ts          # Mapping, preview, result and history contracts
│   │   ├── reports/
│   │   │   ├── components/       # Dashboard and tests
│   │   │   ├── lib/              # BigInt chart ratios and date presets, tests
│   │   │   ├── api.ts            # Typed reporting requests and response assembly
│   │   │   └── types.ts          # Report response contracts
│   │   └── data/
│   │       ├── components/       # Export/reset settings and tests
│   │       └── types.ts          # Data status and ledger export contracts
│   ├── shared/
│   │   ├── api/                  # HTTP client, ApiError, error helpers and tests
│   │   ├── lib/                  # Money formatting and recorded-date helpers
│   │   ├── types/                # Ledger contracts used across features
│   │   └── ui/                   # Reusable accessible native Modal
│   └── test/
│       ├── setup.ts              # DOM matchers/dialog setup
│       └── fixtures/             # Synthetic fixtures shared by unit/browser tests
├── e2e/                          # TypeScript Playwright scenarios
├── public/examples/              # Downloadable synthetic CSV
├── tsconfig.json                 # Strict source/test/config type checking
├── vite.config.ts
└── playwright.config.ts
```

Keep a feature's components, helpers and response types with that feature. Put code in `shared/` only when it is reused across features or forms a general infrastructure/UI boundary. Shared production code must not import features or application composition. `app/` connects features; reusable UI must not import application state. Keep tests next to the module they verify; `test/fixtures` is test-only and never imported by production code. Avoid empty service/store/hook folders until there is a concrete need. This structure is a project convention, not a claim that one folder layout suits every application.

PascalCase names identify React components, camelCase identifies functions/variables, and type-only imports keep runtime dependencies explicit. Relative imports expose dependency direction without an alias/config layer. The existing global stylesheet is retained to preserve appearance; feature CSS can be extracted when a feature needs independent styling.

## Type and data rules

All application components, helpers, unit/browser tests, fixtures and configuration are `.ts`/`.tsx`. `strict`, unused-variable/parameter checks, isolated modules, type-only imports and consistent filename casing are enabled. No `any`, TypeScript suppression directives or unchecked JavaScript source are used to make the migration pass. Library declarations are skipped; application, tests and config are checked.

Request/response, component prop, form event and nullable asynchronous state types are explicit. The HTTP client parses JSON as `unknown`; endpoint generics describe backend contracts and are **not runtime schema validation**. Server validation and error handling remain required. CSV response mappings permit nullable optional columns separately from the editable string-valued form. Test mocks deliberately accept unknown/partial responses without weakening production contracts.

Money remains exact decimal text through request serialization, JSON normalization, rendering and export. Reports use BigInt minor units, with Number conversion limited to bounded chart geometry. Transaction source/confidence metadata, import idempotency, report scope, coverage warnings and confirmation flows are preserved. The shared dialog owns native focus/Escape behavior and closes its captured element on cleanup.

## Checks

```sh
npm run typecheck
npm run format:check
npm test
npm run build
PLAYWRIGHT_CHANNEL=chrome npm run test:e2e
```

`build` runs `tsc --noEmit` before Vite. Vite alone does not type-check. `npm run format` applies the pinned Prettier settings; use it after edits. TypeScript, React types, Node types and Prettier are locked development dependencies. There is no new state-management library, router or runtime API dependency.

The normal browser suite uses synthetic intercepted API fixtures at desktop/mobile sizes. The real-backend scenario is skipped there and is run against an isolated Spring Boot/H2 server from the repository root:

```sh
RUN_BROWSER_JOURNEY=true ./backend/mvnw -f backend/pom.xml -Dtest=LocalBrowserJourneyTest test
```

That test uses a random loopback backend port and frontend port 15173; it verifies manual entry, CSV confirmation, category review, reporting, exact JSON download and reset only of its disposable in-memory database. It does not use Neon or stop a user's backend. If Chrome is unavailable, install a supported Playwright browser and set `PLAYWRIGHT_CHANNEL` appropriately. Screenshots and browser artifacts remain ignored under `test-results/`.

## Build and deployment boundary

The build produces `dist/`. A public host would need authentication, HTTPS and a same-origin `/api` route; Vite's development proxy is not shipped in the bundle. Public deployment remains intentionally unconfigured. The UI uses system font fallbacks, with no remote font requests.

Official references: [React with TypeScript](https://react.dev/learn/typescript), [Vite TypeScript support](https://vite.dev/guide/features.html#typescript), [Prettier installation](https://prettier.io/docs/install).

## Excel statements

**Import statement** now accepts `.csv` and genuine Excel 97–2003 `.xls` files. Download either synthetic sample in the dialog, map the columns and confirm only after reviewing the preview. Native Excel date cells become `yyyy-MM-dd`; choose that date format when mapping. Workbooks must contain one visible data sheet. Plain tables use first-row headers without merges/formulas; the supported bank-report profile detects its table below merged account metadata, joins wrapped remarks and suggests mapping. Review inferred debit/credit types before relying on reports. XLSX and disguised HTML files are unsupported. See [XLS requirements and precision rules](../docs/XLS_IMPORT.md).
