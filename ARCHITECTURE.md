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
1. A READY transition enters dispatch.
2. Eligible riders are selected from capacity and availability state.
3. A 30-second database-backed Offer is created.
4. Acceptance locks the offer/order and validates expiry, ownership, status, and capacity.
5. Expired offers are marked EXPIRED and the next rider is attempted.

## Payment flow
The exact raw body is HMAC-verified using a constant-time comparison. Timestamp replay checks occur before processing. Payment event IDs are unique in PostgreSQL, and amount/order updates are transactional.

## Locking
Pessimistic locks protect order and offer acceptance. A rider capacity field is updated inside the same transaction. Unique idempotency keys and event IDs provide duplicate protection.

## Redis
Rider GEO members use `riders:geo`. Location TTL keys expire after 60 seconds. Redis GEO and TTL keys are cache-like availability data; PostgreSQL remains authoritative for assignment.

## Scaling
At 50,000 orders/day this design can scale vertically or run multiple application instances with PostgreSQL row locks and Redis GEO. Add a Redis Stream consumer and dedicated worker instances as dispatch volume increases.
