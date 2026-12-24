# Tomato Live

Tomato Live is a Spring Boot 3 modular-monolith backend for order dispatch and live rider tracking.

**GitHub:** [Piyushthakur99/tomato-live-backend](https://github.com/Piyushthakur99/tomato-live-backend)

## Features
- JWT registration/login with CUSTOMER, RESTAURANT, RIDER, and ADMIN roles
- Idempotent order creation and legal status transitions
- Redis GEO rider location ingestion and 60-second availability
- 30-second rider offers with database locking and capacity enforcement
- SSE tracking and deterministic database-backed support
- HMAC-SHA256 payment webhooks with replay protection and idempotency
- Swagger UI, actuator health, Flyway migration entrypoint, Docker Compose

## Run locally
```bash
mvn spring-boot:run
```
Set a local `JWT_SECRET` of at least 32 bytes and `WEBHOOK_SECRET` before starting. `.env.example` documents names and formats but Maven does not load it automatically.

## Test
```bash
mvn test
```

## Docker
```bash
Copy-Item .env.example .env
# Edit .env and set strong DATABASE_PASSWORD and JWT_SECRET values.
mvn package
docker compose up --build
```

Compose starts PostgreSQL and Redis with persistent volumes and waits for both health checks before starting the application. Docker is not installed in the verification environment, so Compose startup could not be executed.

## Environment variables
| Name | Purpose | Default |
|---|---|---|
| DATABASE_URL | JDBC URL | H2 local memory |
| DATABASE_USERNAME | Database user | sa |
| DATABASE_PASSWORD | Database password | empty |
| REDIS_URL | Redis URL | redis://localhost:6379 |
| JWT_SECRET | JWT signing secret (required, at least 32 bytes) | none |
| WEBHOOK_SECRET | HMAC secret | whsec_aiopen_r2_test |
| EVAL_ACTORS_ENABLED | Enable eval actor endpoint | false |
| PORT | Render-provided HTTP port | 10000 on Render |
| SERVER_PORT | Local fallback HTTP port | 8080 |

For Render, the application reads Render's `PORT` first (normally `10000`) and falls back to `SERVER_PORT`. Neon requires TLS; use a JDBC `DATABASE_URL` such as `jdbc:postgresql://<host>/<database>?sslmode=verify-full`, with the username and password set separately. Upstash TCP Redis must use a `rediss://default:<token>@<host>:<port>` URL.

## API
- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/orders`
- `GET /api/orders/{id}`
- `POST /api/orders/{id}/status`
- `POST /api/riders/{id}/location`
- `GET /api/riders/{id}/offers`
- `POST /api/riders/{id}/offers/{offerId}/accept`
- `GET /api/orders/{id}/track`
- `POST /api/payments/webhook`
- `POST /api/support/ask`
- `POST /api/eval/actors`

Swagger: `http://localhost:8080/docs`

## Evaluation actors
Set `EVAL_ACTORS_ENABLED=true`, then POST `/api/eval/actors` with riders, restaurants, customers, near coordinates, and rider_capacity.

## Payment webhook
Signature format:
`X-Signature: t=<unix seconds>,v1=<HMAC-SHA256(hex)>`

Payload signed over exactly `<t>.<raw body>`.

## Dispatch
READY orders are durable dispatch work in PostgreSQL. A scheduled worker polls this work after commit and after application restarts, creates a single 30-second offer for the nearest online rider in Redis GEO, and retries without eligible riders using bounded exponential backoff. Offer acceptance locks and refreshes order and rider rows before checking assignment, expiry, and capacity.

This is database-backed polling, not Redis Streams. It avoids a second durability system for this assessment, at the cost of polling and a one-second dispatch interval. Multi-instance polling is serialized by database row locks.

## Production configuration
Activate the `prod` profile and supply JDBC `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `REDIS_URL`, a 32-byte-or-longer `JWT_SECRET`, `WEBHOOK_SECRET=whsec_aiopen_r2_test`, `EVAL_ACTORS_ENABLED=true`, and `SERVER_PORT`. Do not use example passwords. Compose is a self-contained persistent deployment starting point; external providers should supply their own persistent PostgreSQL and Redis URLs.

## Deployment
Deployment target: Render (Docker web service), Neon (managed PostgreSQL), and Upstash (managed Redis). [render.yaml](./render.yaml) describes the Render service and prompts for credentials; it does not create Neon/Upstash accounts or services. Use the same region for all services.

1. Create a Neon project/database. Set `DATABASE_URL` to `jdbc:postgresql://<Neon-host>/<database>?sslmode=verify-full` (do not use the plain `postgresql://` URL); set `DATABASE_USERNAME` and `DATABASE_PASSWORD` separately from Neon’s connection details.
2. Create Upstash Redis and copy its TCP/TLS connection URL into `REDIS_URL` as `rediss://default:<token>@<endpoint>:<port>`. Do not use Upstash REST credentials.
3. Generate a JWT secret locally without displaying it, then paste it directly into Render's `JWT_SECRET` secret field:

   ```powershell
   $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
   $bytes = New-Object byte[] 48
   $rng.GetBytes($bytes)
   $jwtSecret = [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
   Set-Clipboard $jwtSecret
   Remove-Variable jwtSecret,bytes
   $rng.Dispose()
   ```

4. Keep `SPRING_PROFILES_ACTIVE=prod`, `WEBHOOK_SECRET=whsec_aiopen_r2_test`, and `EVAL_ACTORS_ENABLED=true`. Render supplies `PORT`; the application binds to it. Health check path is `/actuator/health`.
5. The Blueprint selects Render's paid `1c-2g` non-sleeping plan for ongoing availability (review account pricing before provisioning). Connect the GitHub repository and deploy after environment values are set.

Render supports streamed HTTP responses; SSE sends comments every 20 seconds and closes after five minutes. Render documents HTTP responses up to 100 minutes. See [Render web services](https://render.com/docs/web-services), [Neon TLS](https://neon.com/docs/connect/connect-securely), and [Upstash Redis TLS URLs](https://upstash.com/docs/redis/howto/connect-client).

**Live URL:** not deployed. The public GitHub repository is available at [Piyushthakur99/tomato-live-backend](https://github.com/Piyushthakur99/tomato-live-backend). Render, Neon, and Upstash provisioning and live endpoint verification remain pending; see [IMPLEMENTATION_REPORT.md](./IMPLEMENTATION_REPORT.md).

## Known verification limits
- Automated integration tests use real Spring/JPA transactions with H2 and a mocked Redis adapter; PostgreSQL, Redis expiry/GEO behavior, and Docker Compose were unavailable locally.
- No live deployment provider credentials or public URL were configured.
- Dispatch uses PostgreSQL polling rather than Redis Streams.
