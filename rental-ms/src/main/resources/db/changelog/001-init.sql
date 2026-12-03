--liquibase formatted sql
--changeset estate:rental-schema
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE rentals (
    id UUID PRIMARY KEY,
    property_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    daily_price_cents BIGINT NOT NULL CHECK (daily_price_cents > 0),
    total_cents BIGINT NOT NULL CHECK (total_cents > 0),
    status VARCHAR(32) NOT NULL CHECK (status IN
        ('RESERVED', 'PAYMENT_PENDING', 'PAID', 'CANCELLED')),
    payment_id UUID UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,
    CONSTRAINT rental_positive_duration CHECK (end_date > start_date),
    CONSTRAINT rental_distinct_parties CHECK (owner_id <> tenant_id),
    CONSTRAINT rentals_no_active_overlap EXCLUDE USING gist (
        property_id WITH =,
        daterange(start_date, end_date, '[)') WITH &&
    ) WHERE (status <> 'CANCELLED')
);

CREATE INDEX rental_tenant_created_idx ON rentals (tenant_id, created_at DESC, id);
CREATE INDEX rental_owner_created_idx ON rentals (owner_id, created_at DESC, id);

CREATE TABLE payment_outbox (
    payment_id UUID PRIMARY KEY,
    rental_id UUID NOT NULL REFERENCES rentals (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT current_timestamp
);

CREATE INDEX payment_outbox_created_idx ON payment_outbox (created_at, payment_id);
