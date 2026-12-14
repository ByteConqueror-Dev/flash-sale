# Flash Sale Platform

[![CI](https://github.com/ByteConqueror-Dev/flash-sale/actions/workflows/ci.yml/badge.svg)](https://github.com/ByteConqueror-Dev/flash-sale/actions/workflows/ci.yml)

A backend for flash sales: many users compete for very little stock, and the system must never sell more than it has.

**Stack:** Java 25, Spring Boot 4, PostgreSQL 17, Redis 8, Apache Kafka, Redisson, Resilience4j, Spring Security (JWT), Flyway, Docker Compose, Testcontainers, k6, GitHub Actions

## Highlights

| Problem | Solution |
|---|---|
| Overselling under concurrency | Atomic Lua script in Redis, backed by a conditional `UPDATE` in PostgreSQL |
| Traffic spikes | Orders are accepted immediately (`202`) and processed through Kafka |
| Lost events between database and broker | Transactional outbox |
| Double clicks and client retries | `Idempotency-Key`, scoped per user |
| Redelivered messages | Reservations and charges keyed by order ID |
| Failed payment | Saga compensation returns the stock |
| Failing or slow payment gateway | Circuit breaker |
| Poison messages | Retries, then a dead letter topic |

## Architecture

```mermaid
flowchart LR
    client([Client]) --> order[order-service :8083]
    admin([Seller]) --> product[product-service :8081]
    admin --> inventory[inventory-service :8082]

    product --> pdb[(product_db)]
    inventory --> idb[(inventory_db)]
    inventory --> redis[(Redis)]
    order --> odb[(order_db)]

    order -- price and sale window --> product
    order -- reserve / release --> inventory
    order <-- order-created --> kafka{{Kafka}}
    order -- charge --> gateway[Payment gateway, simulated]
```

Each service owns its database. The simulated gateway runs inside order-service and is called over HTTP like an external one.

## Order flow

```mermaid
sequenceDiagram
    actor C as Client
    participant O as order-service
    participant K as Kafka
    participant I as inventory-service
    participant P as Payment gateway

    C->>O: POST /api/v1/orders (JWT, Idempotency-Key)
    O->>O: save order and outbox row in one transaction
    O-->>C: 202 PENDING
    O->>K: publish order ID (outbox publisher)
    K->>O: consume
    O->>I: reserve stock
    alt sold out
        O->>O: REJECTED
    else reserved
        O->>P: charge
        alt approved
            O->>O: CONFIRMED
        else declined
            O->>I: release stock
            O->>O: PAYMENT_FAILED
        end
    end
    C->>O: GET /api/v1/orders/{id}
    O-->>C: current status
```

If processing keeps failing, the message is retried 3 times and then moved to `order-created.DLT`, where the order is closed and its stock is returned.

## Load test

`k6 run load-test/flash-sale.js`: 1,000 orders from 200 concurrent users compete for 100 units.

| Result | Value |
|---|---|
| Orders confirmed | 100 |
| Orders rejected (sold out) | 900 |
| Orders in an unexpected state | 0 |
| Stock afterwards | 0 available, 100 reserved |
| Run time | about 9 seconds |

Measured on a single laptop (16 GB RAM) running all services and infrastructure, so these figures show correctness under contention, not production capacity. 2 of 3,475 HTTP requests failed in this run; every order still reached an expected final state.

`k6 run load-test/circuit-demo.js` takes the payment gateway down: the circuit opens, the orders end as `PAYMENT_FAILED`, and all stock is returned.

## Run locally

Requirements: JDK 25, Docker Desktop, and IntelliJ IDEA or Maven. k6 for the load tests.

```bash
docker compose up -d
```

Then run `ProductApplication`, `InventoryApplication` and `OrderApplication`.

| Service | Swagger UI |
|---|---|
| product-service | http://localhost:8081/swagger-ui.html |
| inventory-service | http://localhost:8082/swagger-ui.html |
| order-service | http://localhost:8083/swagger-ui.html |

If your database volume was created before `order_db` existed:
`docker compose exec postgres psql -U flashsale -d flashsale -c "CREATE DATABASE order_db"`

### Try it
1. `POST :8081/api/v1/products`
   ```json
   {"name":"iPhone","price":49999.00,"saleStartsAt":"2026-01-01T00:00:00Z","saleEndsAt":"2030-01-01T00:00:00Z"}
   ```
2. `PUT :8082/api/v1/inventory/{productId}` with `{"quantity":10}`
3. `POST :8083/api/v1/auth/register` with `{"username":"demo","password":"demo-password"}`
4. `POST :8083/api/v1/auth/login` with the same body, then click **Authorize** in Swagger and paste the token
5. `POST :8083/api/v1/orders` with an `Idempotency-Key` header and `{"productId":1,"quantity":1}`
6. `GET :8083/api/v1/orders/{id}` until the status is final

## Tests

```bash
mvn test
```

Docker must be running, because integration tests start real PostgreSQL and Redis containers with Testcontainers.

- 500 concurrent reservations on a stock of 100 succeed exactly 100 times
- Repeated reservations and cancellations for one order take effect once
- Order saga: confirmed, sold out, declined, redelivered and dead-lettered messages
- The circuit breaker opens and stops calling a failing gateway
- Orders require a valid login and are visible only to their owner

## Design decisions

- **PostgreSQL is the source of truth.** Redis holds a copy of available stock so that sold-out requests are turned away before the database. A conditional `UPDATE` still guards every reservation.
- **No database transaction is held open during HTTP calls.**
- **At-least-once delivery.** The outbox may publish a message twice, so the consumer is idempotent.
- **Cache warmup** at startup runs under a Redisson distributed lock. If Redis is unavailable, reservations are designed to fall back to the database.
- **Passwords** are stored as BCrypt hashes. Tokens are signed with HS256 and expire after one hour.
- **Money** is `BigDecimal` / `NUMERIC`. Flyway manages the schema and Hibernate only validates it.

## Known limitations

- Product, inventory and simulator endpoints are not protected, and there is no service-to-service authentication
- The JWT secret has a development default; set `JWT_SECRET` anywhere else
- The payment gateway is simulated
- A timed-out charge may have succeeded at the gateway; a real system must reconcile this
- Inventory does not check that a product ID exists
- Single-node infrastructure; not deployed
