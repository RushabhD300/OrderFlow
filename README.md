# OrderFlow

[![CI](https://github.com/RushabhD300/OrderFlow/actions/workflows/ci.yml/badge.svg)](https://github.com/RushabhD300/OrderFlow/actions/workflows/ci.yml)

OrderFlow is an e-commerce platform whose checkout is designed for the cases that break most stores. Concurrent
buyers race for the last unit. Customers double-click Pay. The payment provider times out halfway through a
charge. It is a Spring Boot API and a React + TypeScript storefront shipped as one deployable, with a Stripe
integration, load tests and CI on real MySQL.

**Live demo: [orderflow-du12.onrender.com](https://orderflow-du12.onrender.com)**. Sign up for an account,
add something to the cart and pay with the test card `4242 4242 4242 4242` (any future expiry, any CVC). It
runs on Render's free tier with Aiven MySQL and payments use the built-in mock gateway. The free instance
sleeps after 15 minutes without traffic, and waking it can take a few minutes. The admin console isn't public;
see the screenshots below.

**Stack:** Java 21 · Spring Boot 3.4 · Spring Security · JPA / Hibernate · MySQL · Flyway · Stripe ·
Caffeine · Bucket4j · Micrometer · React 19 · TypeScript · Vite · Docker · GitHub Actions · Testcontainers · k6

## Contents

- [Engineering highlights](#engineering-highlights)
- [Screenshots](#screenshots)
- [Architecture](#architecture)
- [Performance and test evidence](#performance-and-test-evidence)
- [How checkout works](#how-checkout-works)
- [Engineering decisions](#engineering-decisions)
- [Tech stack](#tech-stack)
- [Running locally](#running-locally)
- [REST API](#rest-api)
- [Testing](#testing)
- [Project layout](#project-layout)
- [Limitations and next steps](#limitations-and-next-steps)

## Engineering highlights

- **No overselling, no duplicate charges under load.** Six separate k6 flash-sale runs on MySQL put 1,500
  buyers in total (5 runs of 200, 1 run of 500) against 350 units. Every buyer who got the item into the cart
  (921) double-clicked Pay, sending two simultaneous checkouts with the same key: 1,842 checkout requests.
  Exactly 350 units were sold, matching 350 paid orders and 350 charges, with 0 failed requests.
  [Details](#performance-and-test-evidence)
- **Atomic stock reservation in MySQL.** A conditional `UPDATE ... WHERE quantity >= n` reserves stock, with
  row locks taken in product-id order. There is no read-check-write in Java.
- **Idempotent checkout at two levels.** A unique `(customer_id, idempotency_key)` constraint stops duplicate
  orders, and Stripe receives an order-derived idempotency key so it also deduplicates the charge.
- **An InnoDB deadlock found by testing on real MySQL.** The tests passed on H2, then 8 of 9 concurrent
  buyers deadlocked once CI ran them on MySQL. The fix was to reorder lock acquisition.
- **Stripe PaymentIntents with timeout recovery.** A provider timeout is never treated as a decline. The order
  stays pending until a signed Stripe webhook or a scheduled sweeper learns the real outcome from Stripe.
- **Catalog caching with measured results.** With Caffeine, the catalog serves 19,473 req/s at 7.0 ms p95.
  Without it, the same test gets 4,450 req/s at 23.1 ms (4.4× more throughput, 3.3× lower p95).
- **Tests and CI.** 107 backend tests (88.9% line and 79.7% branch coverage) and 21 front-end tests. GitHub
  Actions runs the backend suite on MySQL 8.4 through Testcontainers for every push and pull request.
- **Five correctness bugs found and fixed, each with a regression test.** Three appeared only on real MySQL
  or under k6 load. The other two came from reviewing the payment-timeout and admin-cancel paths. See
  [Engineering decisions](#engineering-decisions).

## Screenshots

| | |
| --- | --- |
| <img src="docs/images/catalog.png" alt="Product catalog with search and type filter"> | <img src="docs/images/checkout-declined.png" alt="Checkout showing a declined card"> |
| **Catalog.** Search and type filter, served by the cached catalog API. | **Checkout.** A declined test card: nothing is charged, stock is released and the cart is kept. |
| <img src="docs/images/order-placed.png" alt="Customer order page after payment"> | <img src="docs/images/admin-orders.png" alt="Admin order console with filters"> |
| **Customer orders.** The paid order, reached from "My orders". | **Admin orders.** Filters by delivery status, payment status, customer and date; the declined order is cancelled. |

## Architecture

```mermaid
flowchart TB
    subgraph Clients["Browser"]
        SPA["React + TypeScript SPA (/app)"]
        JSPB["JSP pages"]
    end

    subgraph Boot["Spring Boot 3.4 · one WAR, one origin"]
        Sec["Spring Security filter chain<br/>session + CSRF · Bucket4j rate limits"]
        REST["REST controllers /api/v1<br/>RFC 7807 errors"]
        MVC["JSP controllers"]
        Webhook["Stripe webhook<br/>HMAC-verified"]
        Catalog["CatalogService<br/>Caffeine cache, 5 s TTL"]
        Checkout["CheckoutService<br/>reserve · charge · settle"]
        Sweeper["@Scheduled sweeper<br/>every 5 min"]
        Pay["PaymentService"]
        Gateway{{"PaymentGateway<br/>Stripe | mock"}}
        Mail["OrderPaidEvent listener<br/>after commit, @Async"]
        Metrics["Micrometer<br/>/actuator/prometheus"]

        Sec --> REST & MVC
        REST --> Catalog & Checkout
        MVC --> Checkout
        Webhook --> Checkout
        Sweeper --> Checkout
        Checkout --> Pay --> Gateway
        Checkout -.-> Mail
        Checkout -.-> Metrics
    end

    SPA -- "JSON + session cookie + CSRF header" --> Sec
    JSPB --> Sec
    SPA -. "card details via Stripe Elements" .-> Stripe
    Catalog --> DB[("MySQL · Flyway")]
    Checkout -- "TX 1: conditional UPDATE<br/>TX 2: SELECT ... FOR UPDATE" --> DB
    Gateway -- "PaymentIntents, no transaction open" --> Stripe[("Stripe")]
    Stripe -- "payment_intent.* events" --> Webhook
    Mail --> SMTP["SMTP, or log if unset"]
```

The REST API, the JSP pages and the React app share one service layer. Dotted arrows are asynchronous (the
after-commit email event) or passive (metrics). Cart and order services are left out for readability.

## Performance and test evidence

The load tests ran with k6 against the app on MySQL 9.7. **The app, MySQL and k6 shared one Apple M3 laptop**
(8 cores, 16 GB), so they competed for CPU. Treat throughput and latency as a floor, not a production benchmark.
The correctness results (exact counts of units, orders and charges) don't depend on hardware. Method, commands
and per-run results: [load-tests/README.md](load-tests/README.md).

### Flash sale: correctness under concurrent double-clicks

Each virtual user (VU) is one buyer. All of a run's buyers start together and try to add the product to their
cart. Those who get it double-click Pay: two simultaneous `POST /api/v1/checkout` calls with one
`Idempotency-Key`. Afterwards the script reads the server's own counts. The runs were separate, so no more than
500 buyers were ever active at once.

| | 5 runs (each: 200 buyers, 50 units) | 1 run (500 buyers, 100 units) | Total |
| --- | ---: | ---: | ---: |
| Concurrent VUs per run | 200 | 500 | n/a (separate runs) |
| Buyers | 1,000 | 500 | 1,500 |
| Reached checkout (got the item in the cart) | 594 (76–154 per run) | 327 | 921 |
| Checkout requests (2 per buyer at checkout) | 1,188 | 654 | 1,842 |
| Units sold = paid orders = successful charges | 50 per run (250) | 100 | 350 |
| Oversold units | 0 | 0 | 0 |
| Buyers with two orders | 0 | 0 | 0 |
| Double-clicks with inconsistent answers | 0 | 0 | 0 |
| Failed HTTP requests (all requests, not only checkout) | 0 of 6,263 | 0 of 3,169 | 0 of 9,432 |
| Checkout p95 latency | 157–570 ms | 885 ms | |

Buyers who arrived after the stock ran out were turned away at "add to cart" and never reached checkout.

<img src="docs/images/k6-flash-sale.png" alt="k6 output of the 500-buyer run: 100 sold, 100 paid orders, 100 charges, all thresholds count==0" width="80%">

The 500-buyer run as k6 printed it (progress lines cut). The first highlighted line is read back from the
server after the run. The four thresholds fail the run if a single unit is oversold, a buyer gets two orders,
or a double-click gets two different answers.

### Catalog: cache on vs off

50 concurrent VUs, no think time, 60 seconds per run, across listing, search and product pages.

| | Requests/s | p50 | p95 | p99 | Errors |
| --- | ---: | ---: | ---: | ---: | ---: |
| Caffeine cache on (default) | **19,473** | 1.6 ms | **7.0 ms** | 14.3 ms | 0 of 1,168,720 |
| Cache off (`SPRING_CACHE_TYPE=none`) | 4,450 | 8.7 ms | 23.1 ms | 83.7 ms | 0 of 267,589 |

<img src="docs/images/k6-catalog.png" alt="Bar chart: 19,473 vs 4,450 requests per second; p95 7.0 vs 23.1 ms" width="100%">

Drawn from the k6 summary files of these two runs.

### Tests: 107 backend, 0 failures

<img src="docs/images/tests-backend.png" alt="./mvnw verify: 107 tests, 0 failures, BUILD SUCCESS" width="80%">

`./mvnw verify` on 2026-11-28. Look for `CheckoutIntegrationTest` (concurrent buyers and double-submits),
`PaymentRecoveryTest` (timeouts and the sweeper) and `StripePaymentGatewayTest` (the real Stripe SDK against a
local stub).

### Coverage: 88.9% of lines, 79.7% of branches

<img src="docs/images/coverage.png" alt="JaCoCo report: 140 of 1,258 lines missed, 71 of 349 branches missed" width="100%">

The JaCoCo report from the same run, with nothing excluded. The checkout logic in `service` has 95% of its lines
covered. The weakest package is `web` (77%), mostly the JSP controllers' error branches.

### Front-end tests: 21 passing

<img src="docs/images/tests-frontend.png" alt="Vitest: 6 files, 21 tests passed" width="80%">

### CI: green on every push

<img src="docs/images/ci-run.png" alt="GitHub Actions run: tests on MySQL, frontend, Docker image and deploy jobs all green" width="100%">

The workflow run for the latest merge to `main`. Tests run on MySQL 8.4 through Testcontainers, and the image
build only starts once both test jobs pass. In this run the deploy job skipped itself because the Render deploy
hook wasn't configured yet; it is now, so every merge to `main` that passes CI redeploys the live demo.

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

### The database prevents overselling, not the application

Stock is reserved with a conditional `UPDATE ... WHERE quantity >= n`, which is atomic in InnoDB. There's no
read-check-write in Java, so there's no window for two buyers to both see "1 left".

### Reserve stock before inserting the order (bug 1, found by MySQL in CI)

Inserting `order_items` first takes a shared lock on the product row for the foreign-key check, and the
`UPDATE` then needs an exclusive lock. Concurrent buyers deadlocked trying to upgrade their locks (InnoDB error
1213). H2 doesn't lock this way, so the problem appeared only once CI ran the tests on real MySQL. Products are
locked in id order, so overlapping carts can't deadlock each other either.

### Idempotency at two levels

The client sends one `Idempotency-Key` per checkout attempt, enforced by a unique
`(customer_id, idempotency_key)` constraint. The provider gets a key derived from the order id, so Stripe also
deduplicates the charge. The React client resends the same key only when the outcome is unknown (network error
or 5xx) and uses a new key after a definite answer.

### A double-click must get one consistent answer (bugs 2 and 3, found by k6)

Two same-key submits race in two ways. In the first, the twin waits on the product row lock and then sees stock
at 0. In the second, the twin reads the cart after the first submit has already emptied it. Either way the
customer was shown "sold out" or "cart is empty" for a purchase that went through. Checkout now replays the
committed same-key order whenever reserving fails for one of those reasons.

### No answer is not a decline (bug 4)

A gateway timeout used to fail the order and release its stock, even though the card may have been charged.
`PaymentResult` now has three outcomes: SUCCEEDED, FAILED and UNKNOWN. Unknown orders stay PENDING until the
webhook or the sweeper learns the real outcome from Stripe.

### Settling is row-locked and idempotent

The checkout thread, a webhook redelivery and the sweeper can race on the same order. `SELECT ... FOR UPDATE`
makes the "still PENDING?" check and the update a single step. A concurrency test that settles one order from
six threads fails 3 out of 3 runs without the lock.

### The payment call happens outside any transaction

Checkout is two short transactions with the gateway call between them. A slow or hanging provider therefore
holds no row locks, so it can't stall other buyers of the same product.

### Admins can't cancel a payment in flight (bug 5)

Cancelling a PENDING-payment order released its stock, and the sweeper later released the same stock again.
Cancellation is now rejected while the payment is pending.

### Side effects run after commit

The confirmation email is a `@TransactionalEventListener(AFTER_COMMIT)` on a bounded `@Async` pool, so a
rolled-back checkout never emails and a slow SMTP server never delays a request. The trade-off: an in-memory
event is lost if the process dies between commit and send. A transactional outbox is the documented next step.

### Card data never touches the server

With Stripe, Elements creates the PaymentMethod inside Stripe's iframe and the API receives only a `pm_` id.
The Stripe gateway refuses raw card numbers. Webhooks are authenticated by their HMAC signature, which is why
that one endpoint is public and CSRF-exempt.

### The cache never causes an oversell

The catalog cache holds immutable DTOs (never JPA entities). Entries expire after 5 seconds and admin writes
evict them immediately. Displayed stock can lag by up to the TTL, but checkout never reads the cache.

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

**Prerequisites:** JDK 21+, and MySQL 8+ or Docker. Maven builds the React app with its own copy of Node, so
Node.js is needed only for front-end development (`npm run dev`). k6 is needed only for load tests.

### 1. Configure and start MySQL

```bash
cp .env.example .env          # set DB_PASSWORD and ADMIN_PASSWORD
docker compose up -d          # optional: MySQL 8.4 on localhost:3306, database "ecommerce"
```

The app reads `.env` on startup, and real environment variables override it. Docker Compose reads the same
`DB_PASSWORD` for the MySQL root password.

### 2. Start the backend

```bash
./mvnw spring-boot:run
```

- React storefront: http://localhost:8080/app/
- JSP pages: http://localhost:8080/users/login (the site root opens the React app)
- Swagger UI: http://localhost:8080/swagger-ui.html

Flyway creates the schema, and an `admin` account is created from `ADMIN_PASSWORD`. To get sample products
and a `demo` customer, set `APP_DEMO_ENABLED=true` and `DEMO_PASSWORD`.

### 3. Pay with the mock gateway or Stripe test mode

**Mock gateway (default)**, with any future expiry and any CVC:

| Card | Result |
| --- | --- |
| `4242 4242 4242 4242` | approved |
| `4000 0000 0000 0002` | declined |
| `4000 0000 0000 9995` | insufficient funds |

**Stripe test mode:** set `PAYMENT_PROVIDER=stripe`, `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY` and
`STRIPE_WEBHOOK_SECRET`. To forward webhooks locally, run
`stripe listen --forward-to localhost:8080/api/v1/payments/stripe/webhook`.

### Front-end development

```bash
cd frontend && npm install && npm run dev
```

This serves http://localhost:5173/app/ with hot reload and proxies `/api` and `/users` to port 8080. To skip
the front-end build when running Maven, add `-Dskip.installnodenpm -Dskip.npm`.

### Docker

```bash
docker build -t orderflow .
docker run -p 8080:8080 --env-file .env \
  -e DB_URL=jdbc:mysql://host.docker.internal:3306/ecommerce orderflow
```

The image is a multi-stage build: Maven compiles the API and the React app, and a JRE image runs the WAR as a
non-root user. Inside the container, `localhost` is the container itself, hence `host.docker.internal`.

### Configuration

| Variable | Purpose | Default |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL connection | `jdbc:mysql://localhost:3306/ecommerce`, `root` |
| `ADMIN_PASSWORD` | creates the first admin account | none |
| `APP_DEMO_ENABLED`, `DEMO_PASSWORD` | seed demo products and a `demo` customer | off |
| `PAYMENT_PROVIDER` | `mock` or `stripe` | `mock` |
| `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY`, `STRIPE_WEBHOOK_SECRET` | Stripe keys | none |
| `RATE_LIMIT_LOGIN`, `RATE_LIMIT_REGISTER`, `RATE_LIMIT_CHECKOUT` | requests per minute | 10, 5, 10 |
| `RATE_LIMIT_ENABLED` | turn rate limiting off | `true` |
| `SPRING_MAIL_HOST` (+ `_PORT`, `_USERNAME`, `_PASSWORD`) | SMTP for confirmation emails | logged instead |
| `MAIL_FROM` | sender address for emails | `orders@orderflow.local` |
| `PORT` | HTTP port | `8080` |

## REST API

| Method | Path | Access |
| --- | --- | --- |
| `GET` | `/api/v1/products?q=&type=&page=&size=`, `/api/v1/products/{id}` | public (cached) |
| `POST` | `/api/v1/auth/register` | public (rate limited) |
| `POST` | `/users/login` with `Accept: application/json` | public (rate limited) |
| `GET` | `/api/v1/me` | logged in |
| `GET` | `/api/v1/cart` | customer |
| `POST` | `/api/v1/cart/items` | customer |
| `PATCH` `DELETE` | `/api/v1/cart/items/{itemId}` | customer |
| `POST` | `/api/v1/checkout` (`Idempotency-Key` header; card fields or `paymentMethodId`) | customer (rate limited) |
| `GET` | `/api/v1/orders`, `/api/v1/orders/{id}` | customer |
| `POST` | `/api/v1/admin/products` | admin |
| `PUT` `DELETE` | `/api/v1/admin/products/{id}` (`PUT` takes `If-Match: <version>`) | admin |
| `GET` | `/api/v1/admin/orders?status=&paymentStatus=&customer=&from=&to=` | admin |
| `PATCH` | `/api/v1/admin/orders/{id}/status` | admin |
| `GET` | `/api/v1/payments/config` | public |
| `POST` | `/api/v1/payments/stripe/webhook` | Stripe signature |
| `GET` | `/actuator/health` (public), `/actuator/prometheus` (admin) | |

Checkout answers `201` for a new paid order, `200` for a replay of the same key, `202` when the payment is still
being confirmed, `402` for a decline, `409` when stock runs out, and `429` when rate limited. Errors are RFC 7807
`application/problem+json`.

## Testing

```bash
./mvnw verify                 # 107 tests on H2 + JaCoCo report (target/site/jacoco)
./mvnw verify -Dit.db=mysql   # the same tests on MySQL 8.4 via Testcontainers (needs Docker); CI runs this
cd frontend && npm test       # 21 Vitest + React Testing Library tests
```

Load tests need a running app with demo data and raised rate limits, because every simulated buyer shares one
IP. The full setup is in [load-tests/README.md](load-tests/README.md):

```bash
k6 run -e VUS=50 -e DURATION=60s load-tests/catalog.js
k6 run -e ADMIN_PASSWORD=... -e BUYERS=200 -e STOCK=50 load-tests/checkout.js
```

What the backend suite covers:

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
src/main/resources/db/migration/   Flyway migrations V1–V3
frontend/src/     React app: api/ client, auth/, pages/ (shop and admin), checkout/ (Stripe and demo forms)
load-tests/       k6 scripts, method and results
docs/images/      screenshots used in this README
```

## Limitations and next steps

- Rate-limit buckets and the catalog cache are per instance. Running several instances would need a shared
  store such as Redis.
- Order events are in memory; a transactional outbox would make email delivery survive a crash.
- 3-D Secure challenges are treated as declines, because the synchronous flow has no browser round trip.
- The load tests ran on a single laptop alongside the database; numbers on dedicated hosts will differ.
- The hosted demo serves only the React app. The legacy JSP pages work locally, but on Render's free tier
  (a fraction of one CPU) rendering them hangs, so they aren't part of the demo.
- The free hosting tier sleeps when idle and takes a few minutes to wake, which is why the performance
  numbers above come from local runs and not from the demo.
- Not yet done: product images on S3 and a Playwright end-to-end test.
