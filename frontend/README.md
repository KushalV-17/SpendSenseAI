# SpendSense browser app

React + Vite frontend for the manual transaction ledger. Node 24 LTS is recommended. Node tooling is used to build and serve this frontend; Spring Boot remains the API backend and Neon remains PostgreSQL only.

## Development

Start Spring Boot on `127.0.0.1:8080` using the root README instructions. In a second terminal:

```sh
cd frontend
npm ci
npm run dev
```

Open http://127.0.0.1:5173. Vite proxies `/api` to Spring Boot, so no database credentials or CORS changes are needed in the frontend. If the backend runs on another port, update the proxy target in `vite.config.js`.

The app uses the existing local owner. Start with a synthetic record to explore add, edit, and delete. The UI sends requests to the configured database; deleting requires confirmation and is permanent. A record created outside the active filters may not appear until those filters are cleared.

## Verification

```sh
npm test
npm run build
npx playwright install chromium
npm run test:e2e
```

If Google Chrome is already installed, `PLAYWRIGHT_CHANNEL=chrome npm run test:e2e` uses it instead of downloaded Chromium. Browser tests use synthetic API fixtures on desktop and mobile viewport widths; they do not connect to Neon. Backend integration tests separately verify the category and transaction endpoints with H2. Screenshots are saved under ignored `test-results/`.

## Behaviour

- Listing uses server pagination, totals, sorting, and filters; filters take effect when **Apply filters** is pressed. Reset clears filters and returns to page 1.
- Forms support all transaction types, category selection, date, positive INR amount, description, merchant, account label, and notes. Dates default to today in Asia/Kolkata.
- Changing type clears category to prevent carrying over an incompatible selection. Optional fields are cleared when left blank during editing, following the API's PUT contract.
- Amounts are validated and serialized as decimal text without floating point conversion; API money values are preserved and formatted with Indian digit grouping.
- The interface includes loading, empty, retry, validation, mutation error, and confirmation states. A failed save retains the entered values. Controls are disabled while mutations are in progress.
- Category options come from `/api/v1/categories`; only active system and current-owner categories are returned. Categories that have become unavailable are shown in an edit form until explicitly replaced or cleared.
- The table scrolls inside its container on narrow screens. Native dialogs provide focus containment, Escape handling, and focus restoration.

## Production build

`npm run build` creates `dist/`. A production host must serve these files and route `/api` to Spring Boot on the same origin. The Vite development proxy is not part of the build. Authentication and production deployment remain later work. Fonts use Google Fonts with system-font fallbacks.

## CSV preview

Use **Preview CSV** above the ledger to upload a synthetic statement, map columns, validate rows and cancel. A downloadable fixture is included in the dialog. Upload/mapping do not save transactions. Explicit confirmation saves eligible rows after duplicate decisions and review acknowledgements. Import history retains counts and supports resuming drafts. See [CSV preview limits and formats](../docs/CSV_PREVIEW.md). The API remains Spring Boot; drafts and mapping are persisted in PostgreSQL, survive backend restarts, and expire after 30 minutes. See [confirmation and retry semantics](../docs/CSV_IMPORTS.md).

## Merchant and category review

Use the review/uncategorised quick filters, then **Review** a transaction to correct merchant/category and optionally save a reusable rule. **Merchant rules** lists learned matches and supports confirmed removal. Manual categories are protected from **Re-run automatic rules** unless its override checkbox is explicitly selected. Raw descriptions, source/confidence and protection metadata are shown in the review flow. See [categorisation examples and API](../docs/CATEGORISATION.md).
