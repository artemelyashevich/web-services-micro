--liquibase formatted sql

--changeset dev:2
ALTER TABLE notification_delivery ADD COLUMN expires_at TIMESTAMPTZ;
CREATE UNIQUE INDEX uq_notification_delivery_event_channel ON notification_delivery (event_id, channel);

--rollback DROP INDEX uq_notification_delivery_event_channel;
--rollback ALTER TABLE notification_delivery DROP COLUMN expires_at;
