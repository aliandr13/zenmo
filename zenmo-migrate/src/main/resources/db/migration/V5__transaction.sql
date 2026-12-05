CREATE TABLE transactions
(
    id               UUID PRIMARY KEY        DEFAULT uuidv7(),
    user_id          UUID           NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    account_id       UUID           NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    category_id      UUID           REFERENCES category (id) ON DELETE SET NULL,
    transaction_date DATE           NOT NULL,
    post_date        DATE,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    amount           NUMERIC(19, 2) NOT NULL,
    currency         VARCHAR(3)     NOT NULL,
    merchant         TEXT,
    status           TEXT           NOT NULL,
    description      TEXT,
    -- Transfers between two accounts are stored as two legs (amount < 0 on the source account, amount > 0 on the
    -- destination) that share the same transfer_id. NULL = regular transaction.
    transfer_id      UUID,
    CONSTRAINT transactions_transfer_no_category CHECK (transfer_id IS NULL OR category_id IS NULL),
    CONSTRAINT transactions_transfer_amount_non_zero CHECK (transfer_id IS NULL OR amount <> 0)
);

CREATE INDEX transactions_user_id_idx ON transactions (user_id);
CREATE INDEX transactions_user_id_transaction_date_idx ON transactions (user_id, transaction_date DESC);
CREATE INDEX transactions_account_id_idx ON transactions (account_id);
-- Lookup of a transfer's legs (counterpart join in the list queries, /api/transfers/{id}). The partial unique
-- indexes below can't serve it: their amount < 0 / amount > 0 predicates don't match those queries.
CREATE INDEX transactions_transfer_id_idx ON transactions (transfer_id) WHERE transfer_id IS NOT NULL;
-- At most one outgoing and one incoming leg per transfer.
CREATE UNIQUE INDEX transactions_transfer_out_idx ON transactions (transfer_id) WHERE transfer_id IS NOT NULL AND amount < 0;
CREATE UNIQUE INDEX transactions_transfer_in_idx ON transactions (transfer_id) WHERE transfer_id IS NOT NULL AND amount > 0;
