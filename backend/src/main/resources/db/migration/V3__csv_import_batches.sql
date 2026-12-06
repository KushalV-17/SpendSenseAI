CREATE TABLE import_batches (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    file_name VARCHAR(255) NOT NULL,
    file_hash VARCHAR(64) NOT NULL,
    headers_json TEXT NOT NULL,
    total_rows INTEGER NOT NULL CHECK (total_rows BETWEEN 1 AND 2000),
    status VARCHAR(16) NOT NULL CHECK (status IN ('UPLOADED','PREVIEWED','CONFIRMED','CANCELLED','EXPIRED')),
    expires_at TIMESTAMPTZ NOT NULL,
    mapping_json TEXT,
    mapping_hash VARCHAR(64),
    account_label VARCHAR(120),
    preview_version INTEGER NOT NULL DEFAULT 0,
    idempotency_key VARCHAR(120),
    request_hash VARCHAR(64),
    result_json TEXT,
    confirmed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_import_idempotency UNIQUE (user_id,idempotency_key)
);
CREATE INDEX idx_import_batches_owner_created ON import_batches(user_id,created_at,id);
CREATE INDEX idx_import_batches_expiry ON import_batches(status,expires_at);
CREATE TABLE import_staging_rows (
    id UUID PRIMARY KEY,
    batch_id UUID NOT NULL REFERENCES import_batches(id) ON DELETE RESTRICT,
    row_number INTEGER NOT NULL,
    raw_json TEXT,
    preview_json TEXT,
    fingerprint VARCHAR(64),
    reference_hash VARCHAR(64),
    outcome VARCHAR(16) NOT NULL CHECK (outcome IN ('PENDING','INSERTED','SKIPPED','REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_import_row UNIQUE (batch_id,row_number)
);
CREATE INDEX idx_import_rows_fingerprint ON import_staging_rows(fingerprint,outcome);
CREATE INDEX idx_import_rows_reference ON import_staging_rows(reference_hash,fingerprint,outcome);
ALTER TABLE transactions ADD CONSTRAINT fk_transactions_import_batch
    FOREIGN KEY (import_batch_id) REFERENCES import_batches(id) ON DELETE RESTRICT;
