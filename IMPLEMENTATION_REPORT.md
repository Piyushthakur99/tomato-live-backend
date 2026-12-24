# Final hardening and verification report

Status meanings: **Implemented** describes the code path; **Automated** means a test exercised it; **Manual** means an HTTP check was performed outside the test suite; **Live** means a public deployment was tested.

| Requirement | Implemented | Automated verification | Manual / live verification |
|---|---|---|---|
| M1 Authentication | JWT, BCrypt, roles; public ADMIN self-registration denied | Registration/login, admin denial, customer isolation | Final packaged-JAR registration/login smoke checks; no public URL |
| M2 Orders | Idempotency, payment gate, legal transitions, role checks, admin cancellation audit | Duplicate key, illegal transition, cross-customer access | No deployment |
| M3 Rider location | Redis GEO and 60-second TTL keys; offline scan; coordinate/timestamp validation | HTTP ingestion and offline transition after a mocked ping key expires/disappears | Actual 60-second Redis expiry/GEO not available |
| M4 Dispatch | Persistent READY-order polling, nearest GEO candidates, expiring offers, retry backoff, row locks and refreshed rider capacity | H2/JPA HTTP concurrency tests for competing acceptance and capacity | PostgreSQL/Redis multi-instance behavior not run |
| M5 Tracking | SSE initial/status/location events, ownership checks, ETA | Initial SSE over HTTP; other-customer guard directly exercised; order access isolation tested | Public SSE not tested |
| M6 Payments | Raw-body HMAC, replay window, constant-time compare, amount validation, event idempotency | Invalid and valid signatures, verified order acceptance, duplicate event | No provider webhook |
| M7 Support | Deterministic DB-backed status/location/ETA/delay responses and unavailable-data responses | Real order status, delay classification, missing-order response | No LLM used; not needed |
| Exact evaluation routes | All requested route mappings exist; actors create DB users and return role tokens/capacities | Actor creation/token use, offers shape, order/status/location/payment/tracking/support routes | No external evaluation runner |
| OpenAPI | `/v3/api-docs`, `/docs` | OpenAPI test | Final packaged-JAR HTTP check: docs 200, api-docs 3.1.0 |
| Deployment | Render Free Docker service and production settings exist; datasource URL normalization is published | Maven packaging and configuration review | **Awaiting secret rotation and manual redeploy; no live verification** |

## Test results

Latest `mvn clean verify`: **15 tests passed, 0 failed, 0 skipped**, and the executable JAR was packaged. Five focused datasource/Flyway/Redis URL tests cover credential stripping from `postgres://`, `postgresql://`, and `jdbc:postgresql://` URLs (including `@` and `:` in embedded passwords), preservation of query options, separate credentials, direct Flyway configuration, timeout preservation, and Lettuce TLS URL parsing. The broader tests use a real Spring application, HTTP requests, and JPA transactions with H2; Redis is mocked for application tests. Test-only JWT and webhook signing keys are generated at runtime. The `/healthz` standalone test constructs only the controller, with no database or Redis beans, and the integration test confirms it is public. `git diff --check` passed. The production application was not started locally.

No operational provider tokens, database passwords, JWT secrets, or webhook secrets are tracked; `.env.example` contains only placeholders/sample values. Published Git history still contains an obsolete development JWT fallback and a hard-coded test webhook fixture; these remain because history rewriting was not authorized. The current test source no longer contains the fixture. Treat the historical fixture as public and do not use it with a real payment provider. `.env.local` remains ignored and untracked. The previously exposed Upstash credential was reset with the user's approval; the new credential was not retrieved through MCP. A read-only post-reset `PING` through the Upstash integration returned `PONG`, but a TLS authentication/PING using the current local `REDIS_URL` was rejected, confirming that value is stale and must be replaced manually before application use. A fresh JWT secret was generated locally and stored in `.env.local`; its value is not reported.

The automated suite does not use PostgreSQL or Redis. Docker is unavailable, so the container image build and Compose were not executed. Actual Redis GEO/expiry behavior, PostgreSQL lock behavior, and live HTTP checks remain unverified.

## Deployment status

- Public GitHub repository: [https://github.com/Piyushthakur99/tomato-live-backend](https://github.com/Piyushthakur99/tomato-live-backend).
- The prior deployment preparation is published on `master` at `0f5dc40`; subsequent datasource URL normalization and the focused tests are published on `master`. The current change further strips credentials from already-prefixed JDBC URLs. The unrelated untracked `neon.ts` and npm files remain untouched and unpublished.
- Neon project `weathered-rain-45317160` is linked locally. Its ignored `.env.local` contains credential-free pooled/direct JDBC URLs using `verify-full` and the JVM trust store, plus separate credentials.
- The ignored pooled and direct JDBC URLs target the same Neon database, use separate username/password settings, and require `sslmode=verify-full`. Local DNS resolution previously failed for both hostnames, so local JDBC connectivity remains untested. Authenticated Neon MCP `SELECT 1` succeeded; the target database is `neondb` with zero public base tables. No migration has run.
- Upstash's `REDIS_URL` variable name is present in Render; its value and live connectivity were not inspected in this database-configuration pass. A focused test confirms Lettuce accepts TLS `rediss://` URLs.
- Render has a Free Docker Web Service, Blueprint-managed from `master`, at [https://tomato-live-backend-yptt.onrender.com](https://tomato-live-backend-yptt.onrender.com). Its latest failed deployment logged a JDBC URL with user-info embedded in its authority; the PostgreSQL driver parsed password characters as a port. The application maps `DATABASE_URL` to `spring.datasource.url`, while Flyway maps `DATABASE_URL_UNPOOLED` to its direct migration URL; both now strip embedded credentials and use the separate `DATABASE_USERNAME` and `DATABASE_PASSWORD` variables. Render has the expected environment variable names and no `SPRING_DATASOURCE_URL` override; values were not inspected. The fix is published, but the service has not yet been redeployed or live-verified.
- GET requests to `/healthz`, `/docs`, and `/v3/api-docs` at the public URL were unreachable. No customer/API smoke tests or live application health checks succeeded. The service is not live; no production migration has run.
- The published Git history includes the obsolete development-only JWT fallback described above. It is removed from current runtime configuration; history was not rewritten.

## Deployment instructions and configuration

Use [render.yaml](./render.yaml) to configure one Render Docker web service on `plan: free`; it defines no paid database, disk, worker, or cron job and keeps automatic deploys off. The multi-stage Dockerfile builds the executable JAR from source with Maven and starts it with Java 21. Enter all `sync: false` values as Render secrets. The blueprint sets `SPRING_PROFILES_ACTIVE=prod`, `EVAL_ACTORS_ENABLED=true`, and the process-only health path `/healthz`; `WEBHOOK_SECRET` must be entered manually as a secret. The app uses Render's `PORT`.

| Variable | Exact expected format |
|---|---|
| `DATABASE_URL` | `jdbc:postgresql://<POOLED_HOST>/<DATABASE>?sslmode=require&channel_binding=require` |
| `DATABASE_URL_UNPOOLED` | `jdbc:postgresql://<DIRECT_HOST>/<DATABASE>?sslmode=require&channel_binding=require` |
| `DATABASE_USERNAME` | Neon database username, configured separately from the URL |
| `DATABASE_PASSWORD` | Neon password, configured separately as a Render secret; never embed it in either URL |
| `REDIS_URL` | `rediss://default:<Upstash-TCP-token>@<endpoint>:<port>` |
| `JWT_SECRET` | Random 48-byte value generated locally; paste to Render, never print/commit |
| `WEBHOOK_SECRET` | Required fixed assessment value; enter as a Render secret |
| `EVAL_ACTORS_ENABLED` | `true` |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `PORT` | Supplied by Render; application honors it |
| `SERVER_PORT` | Optional local fallback |

The application accepts `postgres://`, `postgresql://`, and `jdbc:postgresql://` forms, strips embedded URL user-info from both runtime and Flyway URLs, and passes `DATABASE_USERNAME`/`DATABASE_PASSWORD` separately. Use the pooled endpoint for app traffic and the direct endpoint for Flyway. Preserve `sslmode=require&channel_binding=require` in both URLs. Upstash must use its TCP/TLS `rediss://` URL rather than REST credentials. The production profile bounds Hikari's pool to four connections, closes idle connections, and uses finite database-pool and Redis timeouts; it does not add application-level infinite retries. Flyway runs automatically on startup and Hibernate validates the migrated schema. Production health includes one database check and a Redis ping, with health details hidden by Spring Boot's default. SSE comments are sent every 20 seconds; this app's stream expires after five minutes.

### Strict $0 constraints

- Render Free has 750 instance-hours/workspace/month, 5 GB outbound bandwidth and 500 Starter build minutes/month on the Hobby workspace plan. A Free service sleeps after 15 minutes without inbound traffic and typically needs about a minute to wake. It has 0.1 CPU and 512 MB RAM. With no payment method, Render suspends services if outbound bandwidth is exhausted and disables new builds if pipeline minutes are exhausted. A Free service can also be suspended for unusually high service-initiated public traffic.
- Neon Free includes 100 CU-hours/project/month, 1 GB storage/project, 5 GB public egress/project, and mandatory scale-to-zero after 5 minutes idle. Exhausted compute or egress suspends the project until reset.
- Upstash Redis Free includes 250 MB data, 500,000 commands/month, 10 GB bandwidth and one database. The app's rider scan, location writes and dispatch lookups all consume commands.
- The one-second dispatch poll and five-second scan of all riders generate ongoing database/Redis activity while the web process is awake, delaying Neon scale-to-zero and potentially consuming free quotas. Changing those polling rates would affect dispatch/offline-detection latency; no business behavior was changed here.
- Do not add a payment method, choose paid plans, or generate artificial keep-alive traffic. Free resources can be suspended when quotas are reached.

Render's Blueprint plan is now Free and its `autoDeployTrigger: off` requires a manual deploy. Docker build verification remains unavailable because Docker is not installed; the exact local command is `docker build -t tomato-live-backend .`.

Render sends health checks to each running instance every few seconds. Its configured `/healthz` endpoint returns only `ok` and has no database or Redis dependencies; `/actuator/health` remains available separately for dependency diagnostics and can wake/check external services.

### Startup and API behavior

The Render `PORT` takes precedence over `SERVER_PORT`. Production pool and Redis operations have finite timeouts. Neon scale-to-zero may delay the first database connection; startup does not use an application retry loop, and Flyway connects to the direct URL during every production startup. Do not launch against production until the first migration is approved.

Order creation requires `Idempotency-Key`; the database unique constraint prevents duplicate orders. Clients should generate one key per logical order and reuse the exact same key and payload after a timeout or ambiguous response. A concurrent first request can still lose the unique-key race and return an error; retrying with the same key returns the stored order.

SSE tracking emits an initial current snapshot, has no event-ID replay (`Last-Event-ID`) support, and closes after five minutes. After reconnect, clients should GET `/api/orders/{id}` for the latest authorized order state; opening a new SSE connection also sends a fresh tracking snapshot. The public Actuator health endpoint uses Spring Boot's built-in health indicators (including configured database and Redis checks); detail disclosure remains at Spring Boot's default hidden setting, and it does not enumerate application data.

`EVAL_ACTORS_ENABLED=true` remains configured for the assessment contract, but `/api/eval/**` is public in the security filter chain and the actor-creation route has no authentication or rate limiting. This is a security and free-quota exhaustion blocker for public operation unless evaluation access is explicitly required and protected.

## Remaining limitations

- Deployment is not yet verified. The Render environment has the expected variable names, but values were deliberately not read. Set `DATABASE_URL` to the credential-free pooled JDBC URL and `DATABASE_URL_UNPOOLED` to the credential-free direct JDBC URL in the exact format shown above; keep credentials only in `DATABASE_USERNAME` and `DATABASE_PASSWORD`. A secret-like value appeared in an IDE selection, so rotate `JWT_SECRET` directly in Render before deployment. Then manually deploy the latest `master` commit, inspect startup logs, and test the public endpoints.
- System DNS does not resolve Neon endpoints, although public resolvers do. No migrations have been run.
- V1 uses PostgreSQL-compatible types and constraints and contains no destructive statements or extensions. It appears compatible with a fresh database, but has not been applied to Neon. Candidate missing indexes include `offers(order_id)` and query-specific indexes for pending-offer expiry and ready-order dispatch.
- Production startup automatically runs Flyway. The target Neon production database was confirmed empty and the current deployment request authorizes the initial Flyway migration at service startup. Docker is unavailable locally, so the container build remains unverified.
- PostgreSQL-backed concurrency tests, Redis GEO/TTL integration checks, and Docker Compose startup remain outstanding.
- The dispatch queue is durable database polling of READY orders, not Redis Streams; multi-instance locking is implemented but still needs PostgreSQL verification.
- AI support is intentionally deterministic rather than LLM-powered.

## Latest local HTTP smoke checks

- Packaged JAR started on port 8080 using H2/Flyway.
- Packaged JAR also honored an externally supplied Render-style `PORT` value (18081) and returned health `UP`.
- `/actuator/health`: `UP`.
- `/healthz`: HTTP 200 with minimal `ok` response; standalone controller test uses no database or Redis dependencies.
- `/v3/api-docs`: OpenAPI 3.1.0; `/docs`: HTTP 200.
- Customer registration and login returned usable CUSTOMER JWTs.
- `/api/eval/actors` returned HTTP 404 with the default disabled configuration.
- Unauthenticated order access returned HTTP 401.
- Local TCP probes confirmed PostgreSQL (5432) and Redis (6379) are not running.
