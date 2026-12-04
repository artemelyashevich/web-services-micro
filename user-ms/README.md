# Authentication

`user-ms` owns registration, password checks and refresh-token storage. `communication-ms` owns OTP
creation, Redis state, verification and SMTP delivery. `utills` contains shared OTP/Rabbit contracts,
a RabbitMQ request/reply client and an asynchronous notification publisher. UUID identifiers and
existing roles are retained; database schema changes are unnecessary.

Configure PostgreSQL, Redis and the existing Config Server/Eureka integrations for your environment.
Set `AUTH_ACCESS_SECRET` and `AUTH_REFRESH_SECRET` to separate random secrets, each at least 32 UTF-8 bytes.
Configure `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` and optional
`RABBITMQ_VHOST` identically in both services. `user-ms` no longer requires SMTP settings.
See [communication-ms](../communication-ms/README.md) for SMTP and OTP server configuration.

1. `POST /api/v1/auth/registration` with `{"email":"user@example.com"}` sends verification OTP.
2. `POST /api/v1/auth/otp/confirm` with `{"requestId":"...","code":"123456"}` returns a one-time `confirmationToken`.
3. `POST /api/v1/auth/registration/complete` with `confirmationToken`, `password` (at least 8 characters, at most 72 UTF-8 bytes),
   `firstName`, `lastName`, optional `phone` and `avatarUrl` verifies the account and returns access/refresh tokens.
4. `POST /api/v1/auth/login` with `email`, `password` sends a login OTP.
5. `POST /api/v1/auth/login/confirm` with `requestId`, `code` returns access/refresh tokens.
6. `POST /api/v1/auth/refresh` with `refreshToken` rotates both tokens. Only the latest refresh token is accepted.
7. `GET /api/v1/account/me` and `POST /api/v1/account/logout` require `Authorization: Bearer <accessToken>`.
   Logout revokes refresh tokens and the active Redis session.

Preparing registration/login again resends after cooldown; each challenge and confirmation can be consumed once.
On `communication-ms`, `app.otp` supports `ttl` (5m), `resend-cooldown` (1m), `confirmation-ttl` (10m),
`daily-window` (1d), `max-attempts` (5), `daily-request-limit` (20), `daily-failure-limit` (20).
Daily limits are per user and OTP purpose. Responses expose request ID, expiry and resend delay.
A new login replaces the previous active session, matching the template's single-session behavior.

Differences from the template: UUID users, a single real-estate role, first/last names instead of `name`,
no locale or welcome-notification subsystem; `/account/me` returns the safe session projection.
Refresh tokens use the existing `refresh_tokens` table and store SHA-256 hashes only.
Registration placeholders use an unguessable password hash and remain unable to log in until verified.

Run checks with Java 25: `mvn -o -f parent/pom.xml test`.
A full application context needs the external services and environment settings above.

OTP calls use RabbitMQ request/reply with `app.communication.rpc-timeout` (5s). Errors retain their
HTTP codes; missing/invalid replies and transport failures return 503. Requests are never automatically
retried: timeout can occur after an OTP was consumed, so restart the OTP flow after an uncertain result.
Ordinary notifications use `NotificationPublisher` from `utills`, with a recipient, subject, body,
unique ID and absolute expiry. A successful publish confirms broker acceptance, not email delivery.

OTP Lua scripts require a standalone Redis instance: multi-key scripts are not compatible with Redis Cluster hash slots.
