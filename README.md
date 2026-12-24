# Tomato Live

Tomato Live is a Spring Boot 3 modular-monolith backend for order dispatch and live rider tracking.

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

## Test
```bash
mvn test
```

## Docker
```bash
mvn package
docker compose up --build
```

Docker is not installed in the current verification environment, so Compose startup could not be executed here.

## Environment variables
| Name | Purpose | Default |
|---|---|---|
| DATABASE_URL | JDBC URL | H2 local memory |
| DATABASE_USERNAME | Database user | sa |
| DATABASE_PASSWORD | Database password | empty |
| REDIS_URL | Redis URL | redis://localhost:6379 |
| JWT_SECRET | JWT signing secret | local development secret |
| WEBHOOK_SECRET | HMAC secret | whsec_aiopen_r2_test |
| EVAL_ACTORS_ENABLED | Enable eval actor endpoint | false |
| SERVER_PORT | HTTP port | 8080 |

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
READY orders create 30-second offers. Expiry creates the next offer. Pessimistic database locks and database state checks prevent simultaneous assignment and enforce rider capacity.

## Deployment
Use Docker Compose for a VM or a container platform with PostgreSQL and Redis services. Set all environment variables, use the HMAC secret, and set `EVAL_ACTORS_ENABLED=true` for evaluation.
