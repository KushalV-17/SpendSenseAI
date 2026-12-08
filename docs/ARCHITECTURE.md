# Architecture

SpendSense is a modular monolith: React/Vite UI, Java 21 Spring Boot REST service and PostgreSQL on Neon. Neon is used only for PostgreSQL. The frontend uses strict TypeScript and feature-based folders for transactions, imports, reports and data settings, with shared HTTP, UI, types and utilities. Financial totals never depend on AI, browser floating-point arithmetic or a chart library.

```mermaid
flowchart LR
    Browser["Loopback browser: ledger, imports, dashboard"] -->|"/api proxy"| Backend["Spring Boot: controllers and services"]
    Backend -->|"JPA / JDBC"| DB["Neon PostgreSQL"]
    Backend --> Rules["Deterministic rules"]
    Backend -. "explicit optional request" .-> Mock["Disabled / synthetic suggestion provider"]
    Backend --> Export["Private JSON ledger download"]
```

Controllers validate request DTOs; services enforce current-owner scope and transaction boundaries; repositories provide JPA row operations and SQL report aggregates; response DTOs expose a bounded public contract. The local owner is synthetic and authentication-free. Numeric loopback binding, local Host/Origin restrictions and no-store responses apply. These controls do not authorize public hosting.

CSV upload validates bounded UTF-8 content, then stores an expiring draft/staging representation. Mapping previews records without ledger writes. Explicit confirmation takes the owner lock, checks version/idempotency/duplicate decisions and atomically inserts records/receipts. Cancellation/expiry deletes staging rows. Normalisation keeps raw descriptions separate; manual categories outrank user rules, exact synthetic aliases and conservative synthetic keywords. Optional suggestions receive sanitised merchant/category data and cannot write records.

Reporting aggregates owner/currency/date-scoped data with repeatable-read snapshots. Decimal strings preserve money through JSON; the frontend uses BigInt minor units for reconciliation. Separate dashboard requests may observe different committed snapshots. Ledger mutations/import confirmation/reset share owner locking; row updates also lock owned transactions. Export is bounded and read-only; reset is opt-in, explicit and transactional.

Flyway V1–V4 own the schema. There is one runtime deployable backend, no object storage, Redis, queues, bank credentials, bank integrations, SMS ingestion or payment initiation. Remote authentication/deployment is [deferred](DEPLOYMENT.md).
