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
| Deployment | Render Blueprint, Neon JDBC/TLS, Upstash rediss, Render `PORT`, Flyway, health check, and SSE keepalive prepared | Not run | **Not deployed; no URL** |

## Test results

Latest full `mvn test`: **8 tests passed, 0 failed, 0 skipped**. The tests use a real Spring application, HTTP requests, Flyway, H2, and JPA transactions; Redis is a mocked adapter because Redis is not installed or running here. One concurrent capacity test exposed stale locked entity state; assignment now explicitly refreshes the locked order and rider before checking state.

The high-confidence scan found no private keys, provider tokens, JWT tokens, cloud access keys, or operational database/hosting credentials. An earlier local commit contains the former fixed development-only JWT signing fallback; it has been removed from the current runtime configuration and was never a deployment credential. The required shared webhook test value and documented examples are present. Git history was not rewritten. `.env` is ignored and is not tracked.

The full runtime test suite does not use PostgreSQL or Redis. Docker, `psql`, `redis-server`, `redis-cli`, Render CLI, and hosting credentials were unavailable. Docker Compose, actual 60-second Redis expiration, PostgreSQL lock behavior, and live HTTP checks remain unverified.

## Deployment status

- Public GitHub repository: [https://github.com/Piyushthakur99/tomato-live-backend](https://github.com/Piyushthakur99/tomato-live-backend).
- The current `master` branch was published at commit `5d0467414a700031c13bf20913bf4beb87af4f50`; the local worktree is clean.
- No Render/Neon/Upstash provisioning or live deployment was performed; no live application or Swagger URL exists.
- The published Git history includes the obsolete development-only JWT fallback described above. It is removed from current runtime configuration; history was not rewritten.

## Deployment instructions and configuration

Use [render.yaml](./render.yaml) to configure the Render Docker web service (plan `1c-2g`, paid/non-sleeping). Enter all `sync: false` values as Render secrets. The blueprint sets `SPRING_PROFILES_ACTIVE=prod`, `WEBHOOK_SECRET=whsec_aiopen_r2_test`, `EVAL_ACTORS_ENABLED=true`, and health path `/actuator/health`. The app uses Render's `PORT`.

| Variable | Exact expected format |
|---|---|
| `DATABASE_URL` | `jdbc:postgresql://<Neon-host>/<database>?sslmode=verify-full` |
| `DATABASE_USERNAME` | Neon database username |
| `DATABASE_PASSWORD` | Neon password, entered only in Render secret field |
| `REDIS_URL` | `rediss://default:<Upstash-TCP-token>@<endpoint>:<port>` |
| `JWT_SECRET` | Random 48-byte value generated locally; paste to Render, never print/commit |
| `WEBHOOK_SECRET` | `whsec_aiopen_r2_test` |
| `EVAL_ACTORS_ENABLED` | `true` |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `PORT` | Supplied by Render; application honors it |
| `SERVER_PORT` | Optional local fallback |

The Neon connection must be supplied as a JDBC URL, not raw `postgresql://`; TLS and certificate hostname validation use `sslmode=verify-full`. Upstash must use its TCP/TLS `rediss://` URL rather than REST credentials. Flyway runs on startup and Hibernate validates the migrated schema. Production health includes database and Redis checks. SSE comments are sent every 20 seconds; this app's stream expires after five minutes.

## Remaining limitations

- Render creation and Neon/Upstash provisioning remain pending. After deployment, test the public URL for health, docs, actor-token role authentication, order/payment/rider flows, SSE, and support before reporting it live.
- PostgreSQL/Redis-backed integration checks and Docker Compose startup are still needed.
- The dispatch queue is durable database polling of READY orders, not Redis Streams; multi-instance locking is implemented but still needs PostgreSQL verification.
- AI support is intentionally deterministic rather than LLM-powered.

## Latest local HTTP smoke checks

- Packaged JAR started on port 8080 using H2/Flyway.
- Packaged JAR also honored an externally supplied Render-style `PORT` value (18081) and returned health `UP`.
- `/actuator/health`: `UP`.
- `/v3/api-docs`: OpenAPI 3.1.0; `/docs`: HTTP 200.
- Customer registration and login returned usable CUSTOMER JWTs.
- `/api/eval/actors` returned HTTP 404 with the default disabled configuration.
- Unauthenticated order access returned HTTP 401.
- Local TCP probes confirmed PostgreSQL (5432) and Redis (6379) are not running.
