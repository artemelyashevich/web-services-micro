# Communication service

Build with JDK 25, as required by `parent/pom.xml`. From the repository root, run:

```sh
JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 mvn -f parent/pom.xml -pl :communication-ms -am package
```

Adjust `JAVA_HOME` to your JDK 25 installation. In IntelliJ IDEA, also select JDK 25
as the Maven runner JRE. The `-am` option builds the local dependencies alongside the service.

`communication-ms` owns OTP generation, Redis challenge state, verification, rate limits and confirmation tokens.
OTP email delivery and ordinary email notifications use the asynchronous notification queue. The HTTP
authentication API remains in `user-ms`, which currently registers/logs in without an OTP step; the OTP
capability here is standalone pending the planned gRPC wiring between the two services.

Configure `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `RABBITMQ_VHOST`,
`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
`SMTP_FROM`, `SMTP_AUTH` and `SMTP_STARTTLS`. SMTP timeouts are bounded at five seconds.
For local Mailpit use port 1025 with SMTP authentication and STARTTLS disabled.
Keep the broker on a private network and configure transport encryption/credentials in deployed environments;
OTP and notification bodies contain sensitive information and must not be logged.

OTP settings under `app.otp` retain TTL, resend cooldown, confirmation TTL and attempt/daily limits.
A standalone Redis instance is required because the atomic Lua scripts use multiple keys.
Reuse the existing OTP Redis database/prefix when migrating outstanding challenges.

The OTP RPC deadline is checked before mutation. Expired/delayed requests fail closed.
A timeout can occur after an operation has been consumed; clients must not automatically retry OTP verification
or confirmation consumption. A user can request a new challenge after the resend cooldown.
There is no distributed transaction between the user database, OTP Redis and RabbitMQ.

Notifications flow through RabbitMQ → `NotificationListener` → `NotificationService.send` →
PostgreSQL `notification_delivery` → scheduled `NotificationDispatcher` → SMTP.
The consumer acknowledges successful persistence, not SMTP delivery. Redis stores processing claims;
a unique `(event_id, channel)` index prevents duplicate rows after concurrent consumption or redelivery.
Failed message parsing/persistence goes to the dead-letter queue without automatic requeue.

Template commands contain `eventType` (`LOGIN_CODE`, `EMAIL_VERIFICATION`, `WELCOME`), `recipient`,
`params`, optional `locale` (`ru`/`be`, default `ru`) and `userId`, plus `id` and `expiresAtEpochMillis`.
OTP commands supply `code` and `ttlMinutes` in `params`. A `user` map can supply `displayName` and `email`;
otherwise the renderer uses a generic greeting and the explicit recipient. Recipient lookup by user ID
is not implemented: `recipient` is required. Existing `subject`/`body` text commands remain supported;
text is escaped before HTML delivery.

The dispatcher runs every `app.notification.dispatch-delay` (default 2s), retries SMTP failures with
exponential delays up to `app.notification.max-attempts` (default 5), and checks the persisted absolute
expiry immediately before sending. Redis challenge expiry remains authoritative during OTP verification.
SMTP is at-least-once: a crash after SMTP acceptance and before saving the result can cause a duplicate.
Cleanup removes processed rows after `app.notification.retention` (default 30 days).

The service needs PostgreSQL, Redis, RabbitMQ and SMTP, and starts without an HTTP server.
Configure `COMMUNICATION_DB_URL`, `COMMUNICATION_DB_USERNAME` and `COMMUNICATION_DB_PASSWORD` for the database
(`COMMUNICATION_DB_USER` is used by config-server). Liquibase applies the local changelog at startup.
Migration `002-notification-delivery-expiry.sql` adds expiry and a unique index; existing duplicate
`(event_id, channel)` rows must be resolved before applying it. No existing records are removed automatically.
