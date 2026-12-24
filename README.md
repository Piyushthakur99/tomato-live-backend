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
| DATABASE_URL | JDBC URL for application traffic | H2 local memory |
| DATABASE_URL_UNPOOLED | Required direct JDBC URL for Flyway migrations in production | none |
| DATABASE_USERNAME | Database user | sa |
| DATABASE_PASSWORD | Database password | empty |
| REDIS_URL | Redis URL | redis://localhost:6379 |
| JWT_SECRET | JWT signing secret (required, at least 32 bytes) | none |
| WEBHOOK_SECRET | Required HMAC secret | none |
| EVAL_ACTORS_ENABLED | Enable eval actor endpoint | false |
| PORT | Render-provided HTTP port | 10000 on Render |
| SERVER_PORT | Local fallback HTTP port | 8080 |

For Render, the application reads Render's `PORT` first (normally `10000`) and falls back to `SERVER_PORT`. Use these credential-free Neon URL formats:

```text
DATABASE_URL=jdbc:postgresql://<POOLED_HOST>/<DATABASE>?sslmode=require&channel_binding=require
DATABASE_URL_UNPOOLED=jdbc:postgresql://<DIRECT_HOST>/<DATABASE>?sslmode=require&channel_binding=require
DATABASE_USERNAME=<Neon username>
DATABASE_PASSWORD=<Neon password>
```

Use the pooled host for application traffic and the direct host for Flyway migrations. `postgres://`, `postgresql://`, and already-prefixed `jdbc:postgresql://` URLs are accepted; any embedded username/password is stripped before either PostgreSQL driver receives the URL. Credentials are applied separately from `DATABASE_USERNAME` and `DATABASE_PASSWORD`. Upstash TCP Redis must use a `rediss://default:<token>@<host>:<port>` URL.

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
Activate the `prod` profile and supply PostgreSQL JDBC or provider-scheme `DATABASE_URL` and `DATABASE_URL_UNPOOLED` values, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `REDIS_URL`, a 32-byte-or-longer `JWT_SECRET`, `WEBHOOK_SECRET`, and `EVAL_ACTORS_ENABLED=true`. The application uses the pooled database URL for normal traffic; Flyway requires and uses the direct URL. Do not use example passwords. Compose is a self-contained persistent deployment starting point; external providers should supply their own persistent PostgreSQL and Redis URLs.

## Deployment
Deployment target: Render (Docker web service), the existing Neon PostgreSQL database, and the existing Upstash Redis database. [render.yaml](./render.yaml) describes the Render service and prompts for credentials; it does not create Neon/Upstash accounts or services. Use the same region for all services.

1. Configure the pooled and direct Neon URLs in the exact format shown above, with `DATABASE_URL` using the pooled host and `DATABASE_URL_UNPOOLED` using the direct host. Enter `DATABASE_USERNAME` and `DATABASE_PASSWORD` separately in Render; do not embed credentials in either URL. The application also strips embedded credentials if a provider URL is supplied.
2. Use the existing Upstash Redis database and copy its current TCP/TLS connection URL into `REDIS_URL` as `rediss://default:<token>@<endpoint>:<port>`. After credential rotation, update both the ignored local `.env.local` and Render directly. Do not use Upstash REST credentials.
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

4. Keep `SPRING_PROFILES_ACTIVE=prod` and `EVAL_ACTORS_ENABLED=true`; enter `WEBHOOK_SECRET` as a Render secret using the required assessment value. Render supplies `PORT`; the application binds to it. Render's lightweight health-check path is `/healthz`; use `/actuator/health` separately for dependency diagnostics.
5. The Blueprint selects Render's Free web-service plan, keeps automatic deploys off, and adds no disk or paid datastores. Connect the GitHub repository and deploy manually only after reviewing the migration and security blockers in [IMPLEMENTATION_REPORT.md](./IMPLEMENTATION_REPORT.md). Flyway runs automatically on application startup; the target database was verified empty, but no migration has been applied.

Render supports streamed HTTP responses; SSE sends comments every 20 seconds and closes after five minutes. Render documents HTTP responses up to 100 minutes. See [Render web services](https://render.com/docs/web-services), [Neon TLS](https://neon.com/docs/connect/connect-securely), and [Upstash Redis TLS URLs](https://upstash.com/docs/redis/howto/connect-client).

### Free-tier limits and reliability

- Render Free provides 750 instance-hours per workspace/month, 5 GB outbound bandwidth and 500 build-pipeline minutes on the Hobby workspace plan. The service sleeps after 15 minutes without inbound traffic and may take about a minute to wake. Its 0.1 CPU / 512 MB RAM limit may make JVM startup slow or memory-constrained. With no payment method, exceeded bandwidth suspends services and exhausted build minutes disable new builds; keep a payment method off to prevent charges.
- Neon Free provides 100 compute-hours per project/month, 1 GB database storage and 5 GB public egress. Compute scales to zero after 5 minutes idle; quota exhaustion suspends compute until reset. This app's 1-second dispatch polling and 5-second rider scan can keep Neon active while the Render process is awake, so the free compute allowance is a material usage risk.
- Upstash Redis Free provides 250 MB data, 500,000 commands/month, 10 GB bandwidth and one database. Rider scans, location updates and dispatch lookups consume commands; hitting limits can make those operations fail until reset.
- Do not send synthetic keep-alive traffic. Accept cold starts and monitor each provider's usage dashboard. Render may suspend a Free service that initiates unusually high public traffic, including requests to Neon and Upstash.

**Render service:** [tomato-live-backend](https://tomato-live-backend-yptt.onrender.com) is a Free Docker web service. The latest failed deployment reported a PostgreSQL URL containing username/password in its authority, which the driver tried to parse as a port. The published fix strips URL user-info from both datasource URLs and keeps `DATABASE_USERNAME` / `DATABASE_PASSWORD` separate. Automatic deploys are off; the service has not been redeployed or verified. Render has the expected environment variable names and no `SPRING_DATASOURCE_URL` override; values were not inspected. Rotate `JWT_SECRET` in Render before manually deploying because a secret-like value appeared in an IDE selection. See [IMPLEMENTATION_REPORT.md](./IMPLEMENTATION_REPORT.md).

## Known verification limits
- Automated integration tests use real Spring/JPA transactions with H2 and a mocked Redis adapter; PostgreSQL, Redis expiry/GEO behavior, and Docker Compose were unavailable locally.
- The public Render URL exists, but the latest deployment failed and health/docs HTTP probes were unreachable. Docker is not installed locally; Render must build the container after the environment is corrected.
- Dispatch uses PostgreSQL polling rather than Redis Streams.
