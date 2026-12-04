--liquibase formatted sql
--changeset payment-ms:001
CREATE TABLE balances (
    user_id uuid PRIMARY KEY,
    cents bigint NOT NULL DEFAULT 0 CHECK (cents >= 0)
);

CREATE TABLE balance_top_ups (
    user_id uuid NOT NULL REFERENCES balances(user_id),
    idempotency_key uuid NOT NULL,
    amount_cents bigint NOT NULL CHECK (amount_cents BETWEEN 1 AND 100000000),
    balance_after_cents bigint NOT NULL CHECK (balance_after_cents >= 0),
    PRIMARY KEY (user_id, idempotency_key)
);

CREATE TABLE payment_attempts (
    id uuid PRIMARY KEY,
    rental_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    owner_id uuid NOT NULL,
    amount_cents bigint NOT NULL CHECK (amount_cents > 0),
    due_at timestamptz NOT NULL,
    paid boolean,
    published_at timestamptz,
    CHECK (tenant_id <> owner_id),
    CHECK (published_at IS NULL OR paid IS NOT NULL)
);

CREATE INDEX payment_attempts_due ON payment_attempts(due_at, id) WHERE paid IS NULL;
CREATE INDEX payment_attempts_outbox ON payment_attempts(due_at, id)
    WHERE paid IS NOT NULL AND published_at IS NULL;
