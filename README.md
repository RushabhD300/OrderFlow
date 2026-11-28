# OrderFlow

[![CI](https://github.com/RushabhD300/OrderFlow/actions/workflows/ci.yml/badge.svg)](https://github.com/RushabhD300/OrderFlow/actions/workflows/ci.yml)

OrderFlow is an e-commerce platform whose checkout is designed for the cases that break most stores. Concurrent
buyers race for the last unit. Customers double-click Pay. The payment provider times out halfway through a
charge. It is a Spring Boot API and a React + TypeScript storefront shipped as one deployable, with a Stripe
integration, load tests and CI on real MySQL.

<p>
  <img src="docs/images/catalog.png" alt="Catalog" width="49%">
  <img src="docs/images/checkout-declined.png" alt="Checkout with a declined card" width="49%">
  <img src="docs/images/order-placed.png" alt="Order placed" width="49%">
  <img src="docs/images/admin-orders.png" alt="Admin order console" width="49%">
</p>

## Highlights

- **Zero oversells and zero duplicate charges under load.** In k6 flash sales on MySQL, 1,500 buyers raced
  for 350 units. The 921 who reached checkout double-clicked Pay, sending 1,842 concurrent requests. Exactly 350
  units were sold: 350 paid orders, 350 charges, 0 failed requests. [Results](load-tests/README.md)
- **The catalog serves 4.4× the throughput with caching:** 19.5k req/s at 7 ms p95 with Caffeine, against
  4.45k req/s at 23 ms without it.
- **A provider timeout is never treated as a decline.** The order stays pending and is settled by a signed
  Stripe webhook or by a sweeper that asks Stripe what happened.
- **Tests:** 105 backend tests (88.8% line and 79.7% branch coverage) and 21 front-end tests. CI runs the
  backend tests on MySQL 8.4 through Testcontainers.
- **Five correctness bugs found and fixed, each with a regression test.** Three surfaced only on real MySQL
  or under k6 load; two came from code review. See [Engineering decisions](#engineering-decisions).

## Proof

Screenshots of the actual runs behind the numbers above, so you can check them rather than take them on trust.

### Tests: 105 backend, 0 failures

<img src="docs/images/tests-backend.png" alt="./mvnw verify: 105 tests, 0 failures, BUILD SUCCESS" width="80%">

`./mvnw verify` on 2026-11-28. Look for `CheckoutIntegrationTest` (concurrent buyers and double-submits),
`PaymentRecoveryTest` (timeouts and the sweeper) and `StripePaymentGatewayTest` (the real Stripe SDK against a
local stub).

### Coverage: 88.8% of lines, 79.7% of branches

<img src="docs/images/coverage.png" alt="JaCoCo report: 141 of 1,258 lines missed, 71 of 349 branches missed" width="100%">

The JaCoCo report from the same run, with nothing excluded. The checkout logic in `service` has 95% of its lines
covered. The weakest package is `web` (76%), mostly the JSP controllers' error branches.

### Front-end tests: 21 passing

<img src="docs/images/tests-frontend.png" alt="Vitest: 6 files, 21 tests passed" width="80%">

### Flash sale: 500 buyers, 100 units, every buyer double-clicks Pay

<img src="docs/images/k6-flash-sale.png" alt="k6 flash sale output: 100 sold, 100 paid orders, 100 charges, all thresholds count==0" width="80%">

Real k6 output (the progress lines are cut). The first highlighted line is read back from the server after the
run: units sold, paid orders and successful charges all equal the stock. The four thresholds fail the run if a
single unit is oversold, a buyer gets two orders, or a double-click gets two different answers.

### Catalog: 4.4× the throughput with the cache

<img src="docs/images/k6-catalog.png" alt="Bar chart: 19,473 vs 4,450 requests per second; p95 7.0 vs 23.1 ms" width="100%">

Drawn from the k6 summary files of the two runs in [load-tests/README.md](load-tests/README.md).

### CI: green on every push

<img src="docs/images/ci-run.png" alt="GitHub Actions run: tests on MySQL, frontend, Docker image and deploy jobs all green" width="100%">

The workflow run for the latest merge to `main`. Tests run on MySQL 8.4 through Testcontainers, and the image
build only starts once both test jobs pass. The deploy job is green because it skips itself until the Render
deploy hook is configured; the app isn't hosted yet.

## Architecture

```mermaid
flowchart LR
    Browser["React + TypeScript SPA<br/>(/app, Vite build)"] -->|"session cookie + CSRF header"| API
    Browser -. "card data (Stripe Elements iframe)" .-> Stripe[(Stripe)]
    JSP["JSP pages"] --> API
    subgraph Boot["Spring Boot 3.4 (one WAR, one origin)"]
        API["REST API /api/v1<br/>RFC 7807 errors"] --> RL["Bucket4j rate limits"]
        API --> Cache["Caffeine catalog cache"]
        API --> Checkout["CheckoutService"]
        Checkout -->|"TX 1: reserve stock"| DB
        Checkout -->|"no transaction open"| Gateway["PaymentGateway<br/>(Stripe | mock)"]
        Checkout -->|"TX 2: settle (row lock)"| DB
        Checkout -->|"OrderPaidEvent, after commit"| Email["@Async confirmation email"]
        Webhook["Stripe webhook<br/>(HMAC-verified)"] --> Checkout
        Sweeper["@Scheduled sweeper"] -->|"lookup, then settle"| Checkout
        Metrics["Micrometer → /actuator/prometheus"]
    end
    Gateway --> Stripe
    Stripe -->|"payment_intent.*"| Webhook
    DB[(MySQL · Flyway)]
```

## How checkout works

```
POST /api/v1/checkout   Idempotency-Key: <uuid per attempt>
 │
 ├─ key already used by this customer? ───────────────► replay that order (200), never charge again
 │
 ├─ TX 1  UPDATE products SET quantity = quantity - n WHERE id = ? AND quantity >= n
 │        (one row lock per product, taken in id order)  0 rows ─► 409 sold out
 │        INSERT order (payment PENDING); unique (customer_id, idempotency_key)
 │        lost a race to a same-key twin? ──────────────► replay the twin's order
 │
 ├─ charge the provider        ◄── outside any DB transaction: a slow provider holds no locks
 │
 ├─ provider never answered (timeout, outage)? ────────► 202, order stays PENDING, stock stays reserved
 │
 └─ TX 2  SELECT order FOR UPDATE, still PENDING?
          paid     ─► PAID, cart emptied, OrderPaidEvent ─► email after commit         (201)
          declined ─► FAILED + CANCELLED, stock released, cart kept                     (402)

PENDING orders are settled later by the Stripe webhook (payment_intent.succeeded / payment_failed),
or after 15 minutes by the sweeper, which asks Stripe for the order's PaymentIntent before releasing stock.
```

## Engineering decisions

**The database prevents overselling, not the application.** Stock is reserved with a conditional `UPDATE ...
WHERE quantity >= n`, which is atomic in InnoDB. There's no read-check-write in Java, so there's no window for
two buyers to both see "1 left".

**Reserve stock before inserting the order (bug 1, found by MySQL in CI).** Inserting `order_items` first takes
a shared lock on the product row for the foreign-key check, and the `UPDATE` then needs an exclusive lock.
Concurrent buyers deadlocked trying to upgrade their locks (InnoDB error 1213). H2 doesn't lock this way, so the
problem appeared only once CI ran the tests on real MySQL. Products are locked in id order, so overlapping carts
can't deadlock each other either.

**Idempotency at two levels.** The client sends one `Idempotency-Key` per checkout attempt, enforced by a
unique `(customer_id, idempotency_key)` constraint. The provider gets a key derived from the order id, so Stripe
also deduplicates the charge. The React client resends the same key only when the outcome is unknown (network
error or 5xx) and uses a new key after a definite answer.

**A double-click must get one consistent answer (bugs 2 and 3, found by k6).** Two same-key submits race in
two ways. In the first, the twin waits on the product row lock and then sees stock at 0. In the second, the twin
reads the cart after the first submit has already emptied it. Either way the customer was shown "sold out" or
"cart is empty" for a purchase that went through. Checkout now replays the committed same-key order whenever
reserving fails for one of those reasons.

**No answer is not a decline (bug 4).** A gateway timeout used to fail the order and release its stock, even
though the card may have been charged. `PaymentResult` now has three outcomes: SUCCEEDED, FAILED and UNKNOWN.
Unknown orders stay PENDING until the webhook or the sweeper learns the real outcome from Stripe.

**Settling is row-locked and idempotent.** The checkout thread, a webhook redelivery and the sweeper can race
on the same order. `SELECT ... FOR UPDATE` makes the "still PENDING?" check and the update a single step. A
concurrency test that settles one order from six threads fails 3 out of 3 runs without the lock.

**Admins can't cancel a payment in flight (bug 5).** Cancelling a PENDING-payment order released its stock,
and the sweeper later released the same stock again.

**Side effects run after commit.** The confirmation email is a `@TransactionalEventListener(AFTER_COMMIT)` on a
bounded `@Async` pool, so a rolled-back checkout never emails and a slow SMTP server never delays a request.
The trade-off: an in-memory event is lost if the process dies between commit and send. A transactional outbox
is the documented next step.

**Card data never touches the server.** With Stripe, Elements creates the PaymentMethod inside Stripe's
iframe and the API receives only a `pm_` id. The Stripe gateway refuses raw card numbers. Webhooks are
authenticated by their HMAC signature, which is why that one endpoint is public and CSRF-exempt.

**The cache never causes an oversell.** The catalog cache holds immutable DTOs (never JPA entities). Entries
expire after 5 seconds and admin writes evict them immediately. Displayed stock can lag by up to the TTL, but
checkout never reads the cache.

## Performance

Measured with k6 on MySQL 9.7. The app, the database and k6 shared one Apple M3 laptop, so treat absolute
numbers as a floor. Full method and runs are in [load-tests/README.md](load-tests/README.md); the raw k6
output is under [Proof](#proof).

| Scenario | Result |
| --- | --- |
| Catalog, 50 users, cache on | **19,473 req/s**, p95 **7.0 ms**, 0 errors in 1.17M requests |
| Catalog, 50 users, cache off | 4,450 req/s, p95 23.1 ms |
| Flash sale, 5 × 200 buyers for 50 units | 50 sold, 50 paid orders, 50 charges, every run; checkout p95 157–570 ms |
| Flash sale, 500 buyers for 100 units | 100 sold, 100 paid orders, 100 charges; 0 of 3,169 requests failed; p95 885 ms |

## Tech stack

| Layer | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 3.4, Spring MVC, Spring Security, Spring Data JPA / Hibernate, Flyway, MySQL |
| Payments | Stripe PaymentIntents and webhooks (stripe-java), in-process mock gateway for the demo |
| Reliability | Caffeine, Bucket4j, Micrometer + Prometheus, Spring events with `@Async`, `@Scheduled` |
| Front end | React 19, TypeScript, Vite, TanStack Query, React Router, Tailwind CSS, Stripe Elements; JSP pages kept |
| Testing | JUnit 5, Mockito, MockMvc, Testcontainers (MySQL 8.4), H2, JaCoCo, Vitest, React Testing Library, k6 |
| Delivery | Docker (multi-stage, non-root), GitHub Actions, Render blueprint |

## Running locally

Requirements: JDK 21+, MySQL 8+ (or Docker). Node isn't needed, because Maven downloads its own.

```bash
cp .env.example .env          # set DB_PASSWORD and ADMIN_PASSWORD
docker compose up -d          # optional: MySQL on localhost:3306
./mvnw spring-boot:run
```

- React storefront: http://localhost:8080/app/
- JSP pages: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html

Flyway creates the schema, and an `admin` account is created from `ADMIN_PASSWORD`. To get sample products
and a `demo` customer, set `APP_DEMO_ENABLED=true` and `DEMO_PASSWORD`.

**Demo cards** (mock gateway, any future expiry and any CVC): `4242 4242 4242 4242` is approved,
`4000 0000 0000 0002` is declined, and `4000 0000 0000 9995` fails with insufficient funds.

**Stripe test mode:** set `PAYMENT_PROVIDER=stripe`, `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY` and
`STRIPE_WEBHOOK_SECRET`. To forward webhooks locally, run
`stripe listen --forward-to localhost:8080/api/v1/payments/stripe/webhook`.

**Front-end development:** `cd frontend && npm install && npm run dev` serves http://localhost:5173/app/ and
proxies the API to port 8080. Skip the front-end build in Maven with `-Dskip.installnodenpm -Dskip.npm`.

### Configuration

| Variable | Purpose | Default |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL connection | `localhost:3306/ecommerce`, `root` |
| `ADMIN_PASSWORD` | creates the first admin account | none |
| `APP_DEMO_ENABLED`, `DEMO_PASSWORD` | seed demo products and a `demo` customer | off |
| `PAYMENT_PROVIDER` | `mock` or `stripe` | `mock` |
| `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY`, `STRIPE_WEBHOOK_SECRET` | Stripe keys | none |
| `RATE_LIMIT_LOGIN`, `RATE_LIMIT_REGISTER`, `RATE_LIMIT_CHECKOUT` | requests per minute | 10, 5, 10 |
| `SPRING_MAIL_HOST` (+ `_PORT`, `_USERNAME`, `_PASSWORD`) | SMTP for confirmation emails | logged instead |

## REST API

| Method | Path | Access |
| --- | --- | --- |
| `GET` | `/api/v1/products?q=&type=&page=&size=`, `/api/v1/products/{id}` | public (cached) |
| `POST` | `/api/v1/auth/register` | public (rate limited) |
| `POST` | `/users/login` with `Accept: application/json` | public (rate limited) |
| `GET` | `/api/v1/me` | logged in |
| `GET` `POST` `PATCH` `DELETE` | `/api/v1/cart`, `/api/v1/cart/items/{id}` | customer |
| `POST` | `/api/v1/checkout` (`Idempotency-Key` header; card fields or `paymentMethodId`) | customer (rate limited) |
| `GET` | `/api/v1/orders`, `/api/v1/orders/{id}` | customer |
| `POST` `PUT` `DELETE` | `/api/v1/admin/products/{id}` (`PUT` takes `If-Match: <version>`) | admin |
| `GET` `PATCH` | `/api/v1/admin/orders?status=&paymentStatus=&customer=&from=&to=`, `/{id}/status` | admin |
| `GET` | `/api/v1/payments/config` | public |
| `POST` | `/api/v1/payments/stripe/webhook` | Stripe signature |
| `GET` | `/actuator/health` (public), `/actuator/prometheus` (admin) | |

Checkout answers `201` for a new paid order, `200` for a replay of the same key, `202` when the payment is still
being confirmed, `402` for a decline, `409` when stock runs out, and `429` when rate limited. Errors are RFC 7807
`application/problem+json`.

## Testing

```bash
./mvnw verify                 # 105 tests on H2 + JaCoCo report (target/site/jacoco)
./mvnw verify -Dit.db=mysql   # the same tests on MySQL 8.4 via Testcontainers (needs Docker); CI runs this
cd frontend && npm test       # 21 Vitest + React Testing Library tests
k6 run load-tests/checkout.js # see load-tests/README.md
```

- **Concurrency:** 10 buyers racing for the last unit; same-key double-submits, including the last-unit and
  emptied-cart races; six-thread settles of one order; deadlock-free ordering on MySQL.
- **Payments:** the real Stripe SDK against a local stub of the Stripe API (request fields, idempotency header,
  card-error vs outage mapping, search-based lookup, refunds). An offline webhook test covers Stripe being down
  at checkout (202) followed by a signed `payment_intent.succeeded` (PAID), plus forged signatures.
- **Recovery:** timeouts leave orders pending, and the sweeper settles them as paid, releases them, or waits,
  depending on what the provider says.
- **Web and security:** role rules, CSRF, BCrypt, rate limits (429 + `Retry-After`), SPA hosting, a
  real-HTTP contract test of the React client's login flow, and a JSP smoke test on embedded Tomcat.
- **Front end:** the API client (CSRF, problem+json), the idempotency-key policy, decline, out-of-stock and
  pending messages, Stripe Elements sending only the PaymentMethod id, cart limits, and route guards.

## Project layout

```
src/main/java/com/orderflow/
├── api/          REST controllers, Stripe webhook, RFC 7807 error handler
├── service/      Checkout (reserve / charge / settle / sweep), Catalog (cache), Cart, Order, Payment, metrics
├── payment/      PaymentGateway, StripePaymentGateway, MockPaymentGateway, PaymentMethod types
├── event/        OrderPaidEvent and the after-commit email listener
├── security/     SecurityConfig, rate-limit filter, login handlers, CSRF cookie filter
├── repository/   Spring Data JPA repositories, Specifications, row-locking queries
├── config/       caching, async pool, scheduling, SPA hosting, demo data
└── model/ dto/ exception/ web/ (JSP controllers)
frontend/src/     React app: api/ client, auth/, pages/ (shop and admin), checkout/ (Stripe and demo forms)
load-tests/       k6 scripts and results
```

## Limitations and next steps

- Rate-limit buckets and the catalog cache are per instance. Running several instances would need Redis.
- Order events are in memory; a transactional outbox would make email delivery survive a crash.
- 3-D Secure challenges are treated as declines, because the synchronous flow has no browser round trip.
- The load tests ran on a single laptop alongside the database; numbers on dedicated hosts will differ.
- Not yet done: product images on S3 and a Playwright end-to-end test.
