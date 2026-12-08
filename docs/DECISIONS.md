# Architecture decisions

## Existing baseline

One Java 21 Spring Boot backend, one React/Vite frontend and PostgreSQL hosted on Neon. The backend uses the existing package-by-layer structure. Flyway owns additive migrations. Existing authentication-free local ownership is not suitable for public hosting. Neon is used only for PostgreSQL.

## Phase 9: exact chart labels without a new dependency

Category and monthly charts use accessible HTML bars and tables. Financial amounts stay decimal strings and BigInt minor units in the browser. Only ratios bounded to 0–100% become Number values for CSS widths. Monthly bars share one maximum across the full series so comparisons use a consistent visual scale. This avoids adding a chart package or losing precision for large amounts. Labels and tables preserve exact backend totals, including negative savings and unavailable rates. The existing JavaScript frontend remains JavaScript; a TypeScript conversion is unrelated to the dashboard increment.

Reports are separate read requests: a concurrent change may appear between panels. Each report is internally consistent. Users can refresh the report; there is no claim of an atomic dashboard-wide snapshot.

## Phase 10: no external provider by default

The provider-independent optional suggestion layer is disabled unless synthetic mock mode is explicitly selected. Structured output is validated against available compatible categories. Suggestions cannot mutate records; users confirm through the existing correction API. Bounded task execution and generic fallback keep imports and ledger operations independent of an AI service. A real provider requires a separate user choice and backend credential; none is silently selected.

## Phase 11: local release and destructive operations

Local ownership remains authentication-free, so startup requires a numeric loopback address. Host/Origin/fetch-site checks apply to every request (including paths with matrix parameters) and protect local browser access; they are not authentication. System font fallbacks eliminate remote font fetches. Ledger writes now share the owner lock used by imports/rules/reset, with a consistent owner-before-row lock order.

Ledger export is a versioned, exact-decimal JSON attachment capped at 25,000 rows; larger exports fail visibly and can be split by date. This bounds memory and avoids silently truncated downloads. It is not a full backup: PostgreSQL backups/restoration remain explicit operations. Reset is disabled by default and requires server opt-in, backup assertion and an exact phrase. Reset deletes only owner-scoped data in one transaction and preserves schema/shared data. Real-data deletion and backup restore were not performed in this development run.
