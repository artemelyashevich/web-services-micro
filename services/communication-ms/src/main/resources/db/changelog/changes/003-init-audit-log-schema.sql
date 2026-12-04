--liquibase formatted sql

--changeset dev:3
CREATE TABLE audit_log
(
    id          BIGSERIAL PRIMARY KEY,
    event_id    UUID         NOT NULL,
    action      VARCHAR(128) NOT NULL,
    actor_id    VARCHAR(255),
    target_id   VARCHAR(255),
    outcome     VARCHAR(16)  NOT NULL,
    metadata    TEXT,
    occurred_at TIMESTAMPTZ  NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_audit_log_event_id ON audit_log (event_id);
CREATE INDEX idx_audit_log_action ON audit_log (action);
CREATE INDEX idx_audit_log_target_id ON audit_log (target_id);

--rollback DROP TABLE audit_log;
