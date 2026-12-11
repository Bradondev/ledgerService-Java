-- Checkpoint 3: multi-account aggregation, Plaid connections, budgets.
-- V1 is left untouched so databases that already applied it keep working.

-- Hibernate maps java.time.Instant to TIMESTAMPTZ; switch V1's columns over.
ALTER TABLE accounts ALTER COLUMN created_at TYPE TIMESTAMPTZ;
ALTER TABLE transactions ALTER COLUMN created_at TYPE TIMESTAMPTZ;
ALTER TABLE ledger_entries ALTER COLUMN created_at TYPE TIMESTAMPTZ;

CREATE TABLE plaid_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL,
    item_id VARCHAR(255) NOT NULL UNIQUE,
    -- Encrypted with AES-GCM by TokenCipher; never stored in plain text.
    access_token TEXT NOT NULL,
    institution_id VARCHAR(100),
    institution_name VARCHAR(255),
    sync_cursor TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ERROR')),
    last_error VARCHAR(500),
    last_synced_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_plaid_connections_owner ON plaid_connections(owner_id);

ALTER TABLE accounts
    ADD COLUMN subtype VARCHAR(30) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN institution VARCHAR(255),
    ADD COLUMN mask VARCHAR(10),
    ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'PLAID', 'SYSTEM')),
    ADD COLUMN external_id VARCHAR(255),
    ADD COLUMN connection_id UUID REFERENCES plaid_connections(id) ON DELETE SET NULL,
    ADD COLUMN archived BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE INDEX idx_accounts_owner ON accounts(owner_id);
-- Plaid ids are unique per user (Plaid guarantees global uniqueness, but
-- scoping by owner means one user's data can never collide with another's).
CREATE UNIQUE INDEX uq_accounts_owner_external ON accounts(owner_id, external_id);

ALTER TABLE transactions
    ADD COLUMN owner_id UUID,
    ADD COLUMN transaction_type VARCHAR(20) NOT NULL DEFAULT 'TRANSFER'
        CHECK (transaction_type IN ('TRANSFER', 'INCOME', 'EXPENSE', 'ADJUSTMENT', 'REVERSAL')),
    ADD COLUMN category VARCHAR(50),
    ADD COLUMN merchant_name VARCHAR(255),
    ADD COLUMN amount NUMERIC(19, 4),
    ADD COLUMN currency VARCHAR(3),
    ADD COLUMN from_account_id UUID REFERENCES accounts(id),
    ADD COLUMN to_account_id UUID REFERENCES accounts(id),
    ADD COLUMN occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN external_id VARCHAR(255),
    ADD COLUMN reverses_transaction_id UUID REFERENCES transactions(id),
    ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'PLAID', 'SYSTEM')),
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE INDEX idx_transactions_owner_occurred ON transactions(owner_id, occurred_at DESC);
CREATE UNIQUE INDEX uq_transactions_owner_external ON transactions(owner_id, external_id);

-- Balances are computed "as of" when money actually moved (effective_at),
-- not when the row was inserted. That matters for transactions imported from
-- a bank days or weeks after they happened.
ALTER TABLE ledger_entries ADD COLUMN effective_at TIMESTAMPTZ NOT NULL DEFAULT now();
UPDATE ledger_entries SET effective_at = created_at;
CREATE INDEX idx_ledger_entries_account_effective ON ledger_entries(account_id, effective_at);

CREATE TABLE budgets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL,
    category VARCHAR(50) NOT NULL,
    monthly_limit NUMERIC(19, 4) NOT NULL CHECK (monthly_limit > 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    -- "YYYY-MM" of the last over-budget alert, so each budget alerts once a month.
    last_alerted_month VARCHAR(7),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (owner_id, category)
);
