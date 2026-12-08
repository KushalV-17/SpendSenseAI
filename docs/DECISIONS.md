# Architecture decisions

## Existing baseline

One Java 21 Spring Boot backend, one React/Vite frontend and PostgreSQL hosted on Neon. The backend uses the existing package-by-layer structure. Flyway owns additive migrations. Existing authentication-free local ownership is not suitable for public hosting. Neon is used only for PostgreSQL.

## Phase 9: exact chart labels without a new dependency

Category and monthly charts use accessible HTML bars and tables. Financial amounts stay decimal strings and BigInt minor units in the browser. Only ratios bounded to 0–100% become Number values for CSS widths. This avoids adding a chart package or losing precision for large amounts. Labels and tables preserve exact backend totals, including negative savings and unavailable rates. The existing JavaScript frontend remains JavaScript; a TypeScript conversion is unrelated to the dashboard increment.

Reports are separate read requests: a concurrent change may appear between panels. Each report is internally consistent. Users can refresh the report; there is no claim of an atomic dashboard-wide snapshot.
