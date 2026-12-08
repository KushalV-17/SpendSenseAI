# Optional Phase 12: remote deployment readiness

Status: **deferred; not deployed or authenticated**. The delivered MVP runs locally with Neon PostgreSQL. The user explicitly chose to keep the completed MVP local and AI disabled. No public host, identity provider, production domain or budget is selected. Existing loopback-only safeguards intentionally prevent starting local-account mode on a public address.

Before public hosting, replace LocalUserProvider with a session-derived identity and add real authentication. Verify ownership on every ledger, import, rule, report, suggestion and data-management endpoint. Add secure/HttpOnly/SameSite cookies, CSRF protection, logout/session expiry, login throttling and access-control regression tests. Adapt the local Origin/Host guard only after that work; do not simply remove the loopback restriction to deploy the current build.

Choose the host and approve costs; configure HTTPS, exact allowed origins, secret manager, direct migration credentials, pooled runtime credentials where appropriate, database backups and restore drills. Expose only required health details. Keep PostgreSQL private to the backend's credentials and no secrets in React bundles. Use synthetic demo records only, with an explicitly identified demo account. Never copy personal data into portfolio screenshots or an unauthenticated demo.

The architecture and screenshots in this repository document the local MVP and do not assert that Phase 12's authenticated remote acceptance criteria are satisfied. Bank integrations, SMS ingestion, payments, tax/investment advice and future roadmap features remain outside this MVP.
