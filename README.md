# Flash Sale Platform

A flash sale backend built with Java 25, Spring Boot, PostgreSQL and Docker.

## Services

| Service | Port | Database |
|---|---|---|
| product-service | 8081 | product_db |
| inventory-service | 8082 | inventory_db |
| order-service | 8083 | order_db |

### Run
1. Start Docker Desktop
2. In the project folder: `docker compose up -d`
3. Open the folder in IntelliJ and let Maven load (Project SDK 25)
4. Run `ProductApplication`, `InventoryApplication` and `OrderApplication`

Swagger UI: http://localhost:8081/swagger-ui.html and http://localhost:8082/swagger-ui.html

### Try it
1. `POST :8081/api/v1/products`
```json
{"name":"iPhone","description":"Flash deal","price":49999.00,
 "saleStartsAt":"2026-12-20T10:00:00Z","saleEndsAt":"2026-12-20T12:00:00Z"}
```
2. `PUT :8082/api/v1/inventory/1` with `{"quantity":10}`
3. `POST :8082/api/v1/inventory/1/reserve` with `{"quantity":4}` (the third call returns 409)
4. `GET :8082/api/v1/inventory/1`

### Load test
With all three services running: `k6 run load-test/flash-sale.js`

1000 orders from 200 concurrent users compete for 100 units. Expected: exactly 100 reserved.

Existing database volume only: `docker compose exec postgres psql -U flashsale -d flashsale -c "CREATE DATABASE order_db"`

### Authentication
Order endpoints need a JWT. In Swagger UI (http://localhost:8083/swagger-ui.html):
1. `POST /api/v1/auth/register` with `{"username":"demo","password":"demo-password"}`
2. `POST /api/v1/auth/login` with the same body and copy the `token`
3. Click **Authorize**, paste the token, then call the order endpoints

Tokens are HS256, expire after one hour and carry the user ID. A user sees only their own orders. Product, inventory and simulator endpoints are not protected yet.

### Tests
`mvn test` (Docker Desktop must be running: integration tests use Testcontainers).

### Order flow
1. `POST /api/v1/orders` stores the order and an outbox row in one transaction and returns `202 PENDING`
2. The outbox publisher sends the order ID to the `order-created` topic
3. The consumer reserves stock (`RESERVED` or `REJECTED`)
4. It then charges the payment gateway: `CONFIRMED`, or `PAYMENT_FAILED` with the stock returned
5. After 3 failed retries the message goes to `order-created.DLT`; the order gives up and its stock is returned

Delivery is at least once. Reservations and charges are keyed by order ID, so redelivery is harmless.

### Fault tolerance
A Resilience4j circuit breaker protects payment calls. Demo: `k6 run load-test/circuit-demo.js`

Known gaps: a timed-out charge may have succeeded at the gateway, which a real system must reconcile. The gateway here is simulated.

### Design decisions
- Order requests are idempotent through the `Idempotency-Key` header
- No database transaction is held open during HTTP calls
- Redis holds a copy of available stock; a Lua script takes stock atomically, so sold-out requests never reach the database
- PostgreSQL stays the source of truth: a conditional `UPDATE` still guards every reservation
- Cache warmup at startup runs under a Redisson distributed lock
- If Redis is down, reservations fall back to the database
- Each service owns its database
- Flyway manages the schema; Hibernate only validates it
- Money is stored as `BigDecimal` / `NUMERIC`

### Not yet implemented
Product ID verification in inventory-service, admin authorization for product and inventory endpoints, and service-to-service authentication.
