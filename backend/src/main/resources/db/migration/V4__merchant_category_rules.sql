CREATE TABLE merchant_rules (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    merchant_key VARCHAR(255) NOT NULL,
    merchant_display VARCHAR(255) NOT NULL,
    transaction_type VARCHAR(12) NOT NULL CHECK (transaction_type IN ('INCOME','EXPENSE','TRANSFER','REFUND','REVERSAL','UNKNOWN')),
    category_id UUID NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_merchant_rule UNIQUE(user_id,merchant_key,transaction_type)
);
ALTER TABLE transactions ADD COLUMN merchant_match_key VARCHAR(255);
-- Existing MANUAL selections become explicitly high-confidence; category/source are preserved.
UPDATE transactions SET categorisation_confidence=1.000
WHERE categorisation_source='MANUAL' AND category_id IS NOT NULL AND categorisation_confidence IS NULL;
