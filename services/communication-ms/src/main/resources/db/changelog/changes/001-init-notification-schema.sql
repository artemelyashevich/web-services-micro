--liquibase formatted sql

--changeset dev:1
CREATE TABLE notification_delivery
(
    id              BIGSERIAL PRIMARY KEY,
    event           VARCHAR(64),
    user_id         UUID,
    event_id        UUID,
    recipient       VARCHAR(320),
    subject         TEXT,
    channel         VARCHAR(16) NOT NULL,
    body            TEXT        NOT NULL,
    sent_at         TIMESTAMPTZ,
    status          VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    last_error      TEXT,
    attempts        INT         NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notification_delivery_status_next_attempt ON notification_delivery (status, next_attempt_at);
CREATE INDEX idx_notification_delivery_event_channel ON notification_delivery (event_id, channel);
CREATE INDEX idx_notification_delivery_user_id ON notification_delivery (user_id);

--rollback DROP TABLE notification_delivery;
