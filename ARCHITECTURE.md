# Architecture

## Overview

```mermaid
flowchart LR
  C[Client] --> API[Spring Boot API]
  API --> DB[(PostgreSQL)]
  API --> REDIS[(Redis GEO + TTL)]
  API --> SSE[Order SSE Streams]
  PAY[Payment Provider] --> API
```

The implementation is a modular monolith with controllers and services for auth, users, orders, riders, dispatch, payments, tracking, and support.

## API flow
Requests pass through JWT/Security, DTO validation, transaction boundaries, JPA repositories, and the shared error response handler.

## Dispatch flow
1. A committed READY order remains a durable dispatch work item in PostgreSQL.
2. A scheduled worker polls READY orders and uses Redis GEO radius results sorted by distance, the rider ping TTL, and capacity state to choose a rider.
3. A 30-second Offer is inserted while holding a pessimistic lock on the order. An existing unexpired offer prevents duplicate offers.
4. Acceptance locks the offer, order, and rider, refreshes the locked JPA entities, then validates expiry, ownership, status, assignment, and capacity.
5. Expired offers are marked EXPIRED and the next rider is attempted. If no eligible rider exists, the order stores its retry attempt and next-attempt time with capped exponential backoff.

## Payment flow
The exact raw body is HMAC-verified using a constant-time comparison. Timestamp replay checks occur before processing. Payment event IDs are unique in PostgreSQL, and amount/order updates are transactional.

## Locking
Pessimistic locks plus explicit entity refresh protect order and offer acceptance. Rider capacity is checked and updated under the rider row lock in the same transaction, even when simultaneous orders target the same rider. The worker serializes duplicate polls on the order row. Unique idempotency keys and payment event IDs provide duplicate protection.

## Redis
Rider GEO members use `riders:geo`. Location TTL keys expire after 60 seconds. Redis GEO and TTL keys are cache-like availability data; PostgreSQL remains authoritative for assignment.
Production Upstash connections use `rediss://`, enabling TLS in the Redis client. Tracking emits an SSE keepalive comment every 20 seconds to avoid idle proxy closures.

## Scaling
The database-backed worker survives application restarts because READY orders and retry state are stored in PostgreSQL. It is at-least-once polling rather than a Redis Stream; an unexpired offer and database locks make repeated polls safe. At 50,000 orders/day, replace broad worker scans with bounded batches/claiming (for example `SKIP LOCKED`), monitor polling latency, and add dedicated worker instances. Redis GEO remains a location index, not the assignment authority.

Local automated concurrency checks use H2; PostgreSQL lock behavior and Redis GEO/TTL behavior still require deployment-environment verification.
