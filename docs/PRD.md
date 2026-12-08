# Local MVP requirements

One individual records positive-magnitude transactions and selects their type: income, expense, transfer, refund, reversal or unknown. They can edit/delete/filter records, preview/map/confirm CSVs with duplicate review, correct merchants/categories and optionally save a future rule. Reports disclose recorded dates/currency/coverage and distinguish gross expenses from separate refunds/transfers/reversals.

The dashboard shows exact server-calculated income, gross expenses, savings and rates, category/monthly views, ranked merchants/expenses, recent records, previous-period comparison and review counts. Every category/merchant/month/review drill-down has a matching ledger filter. Missing income yields no rate; negative savings stays visible. No sample data is fabricated in normal operation.

Optional suggestions are assistive and default off. Synthetic mock verification requires no subscription. A person must explicitly save a correction to apply a suggestion. Export preserves exact monetary strings. Reset is disabled by default, requires backup confirmation and a typed phrase, and affects only the current owner's records.

Acceptance evidence is in [implementation status](IMPLEMENTATION_STATUS.md), [report formulas](REPORTING_LOGIC.md) and [local release checks](LOCAL_RELEASE.md). Independent synthetic expected totals and automated browser/HTTP tests verify the local MVP; the owner's final hands-on acceptance remains outstanding. Real AI-provider integration and authenticated remote hosting require separate choices. SMS, bank APIs, payments, investing/tax advice and future roadmap features are outside this release.

Synthetic dashboard screenshots: [desktop](images/dashboard-synthetic-desktop.png) and [mobile](images/dashboard-synthetic-mobile.png). These show intercepted test fixtures and do not represent a real bank account or a deployed demo.
