CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(320) UNIQUE,
    password_hash TEXT,
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    default_currency CHAR(3) NOT NULL DEFAULT 'INR',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_default_currency CHECK (default_currency ~ '^[A-Z]{3}$')
);

CREATE TABLE categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    name VARCHAR(100) NOT NULL,
    type VARCHAR(10) NOT NULL,
    icon_key VARCHAR(80),
    colour VARCHAR(32),
    is_system_default BOOLEAN NOT NULL DEFAULT FALSE,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_categories_type CHECK (type IN ('INCOME', 'EXPENSE', 'BOTH')),
    CONSTRAINT ck_categories_system_owner CHECK (NOT is_system_default OR user_id IS NULL)
);

CREATE UNIQUE INDEX uq_categories_system_name_type_active
    ON categories (type, lower(name))
    WHERE user_id IS NULL AND is_archived = FALSE;

CREATE UNIQUE INDEX uq_categories_user_name_type_active
    ON categories (user_id, type, lower(name))
    WHERE user_id IS NOT NULL AND is_archived = FALSE;

CREATE TABLE transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    transaction_date DATE NOT NULL,
    amount NUMERIC(18, 2) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    type VARCHAR(12) NOT NULL,
    description_original TEXT NOT NULL,
    merchant_normalised VARCHAR(255),
    category_id UUID REFERENCES categories(id) ON DELETE RESTRICT,
    categorisation_source VARCHAR(20) NOT NULL DEFAULT 'UNRESOLVED',
    categorisation_confidence NUMERIC(4, 3),
    needs_review BOOLEAN NOT NULL DEFAULT FALSE,
    source VARCHAR(12) NOT NULL DEFAULT 'MANUAL',
    import_batch_id UUID,
    account_label VARCHAR(120),
    reference_hash VARCHAR(128),
    fingerprint VARCHAR(128),
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_transactions_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_transactions_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_transactions_type CHECK (type IN ('INCOME', 'EXPENSE', 'TRANSFER', 'REFUND', 'REVERSAL', 'UNKNOWN')),
    CONSTRAINT ck_transactions_categorisation_source CHECK (
        categorisation_source IN ('MANUAL', 'USER_RULE', 'MERCHANT_RULE', 'KEYWORD_RULE', 'AI', 'UNRESOLVED')
    ),
    CONSTRAINT ck_transactions_confidence CHECK (
        categorisation_confidence IS NULL OR categorisation_confidence BETWEEN 0 AND 1
    ),
    CONSTRAINT ck_transactions_source CHECK (source IN ('MANUAL', 'CSV_IMPORT'))
);

CREATE INDEX idx_transactions_user_date ON transactions (user_id, transaction_date);
CREATE INDEX idx_transactions_user_type_date ON transactions (user_id, type, transaction_date);
CREATE INDEX idx_transactions_user_category_date ON transactions (user_id, category_id, transaction_date);
CREATE INDEX idx_transactions_user_merchant ON transactions (user_id, merchant_normalised);
CREATE INDEX idx_transactions_user_fingerprint ON transactions (user_id, fingerprint);

INSERT INTO categories (name, type, is_system_default) VALUES
    ('Food & Dining', 'EXPENSE', TRUE),
    ('Groceries', 'EXPENSE', TRUE),
    ('Transportation', 'EXPENSE', TRUE),
    ('Shopping', 'EXPENSE', TRUE),
    ('Bills & Utilities', 'EXPENSE', TRUE),
    ('Rent & Housing', 'EXPENSE', TRUE),
    ('Health & Medical', 'EXPENSE', TRUE),
    ('Entertainment', 'EXPENSE', TRUE),
    ('Travel', 'EXPENSE', TRUE),
    ('Education', 'EXPENSE', TRUE),
    ('Personal Care', 'EXPENSE', TRUE),
    ('Subscriptions', 'EXPENSE', TRUE),
    ('Fees & Charges', 'EXPENSE', TRUE),
    ('Gifts & Donations', 'EXPENSE', TRUE),
    ('Other', 'EXPENSE', TRUE),
    ('Salary', 'INCOME', TRUE),
    ('Freelance / Business', 'INCOME', TRUE),
    ('Interest', 'INCOME', TRUE),
    ('Cashback / Rewards', 'INCOME', TRUE),
    ('Refund', 'INCOME', TRUE),
    ('Other Income', 'INCOME', TRUE);
