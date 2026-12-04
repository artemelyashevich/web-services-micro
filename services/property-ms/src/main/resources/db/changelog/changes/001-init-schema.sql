--liquibase formatted sql
--changeset estate:property-001

CREATE TABLE properties (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    title VARCHAR(160) NOT NULL,
    description VARCHAR(4000) NOT NULL,
    city VARCHAR(120) NOT NULL,
    address VARCHAR(255) NOT NULL,
    daily_price_cents BIGINT NOT NULL CHECK (daily_price_cents BETWEEN 50 AND 99999999),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL
);

CREATE INDEX properties_active_created_idx ON properties (created_at DESC, id) WHERE deleted_at IS NULL;
CREATE INDEX properties_active_price_idx ON properties (daily_price_cents, id) WHERE deleted_at IS NULL;
CREATE INDEX properties_active_city_idx ON properties (lower(city)) WHERE deleted_at IS NULL;
