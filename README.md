# OrderFlow

OrderFlow is a role-based e-commerce application with a React + TypeScript storefront, a
server-rendered UI (JSP) and a versioned REST API. Customers browse products, manage a cart and pay
at checkout. Admins manage the catalog and move orders through their delivery lifecycle.

**Stack:** Java 21 · Spring Boot 3.4 · Spring MVC · Spring Security · Spring Data JPA / Hibernate ·
MySQL · Flyway · JSP/JSTL · springdoc-openapi · React 19 · TypeScript · Vite · TanStack Query ·
Tailwind CSS · JUnit 5 · Mockito · MockMvc · Testcontainers · Vitest · React Testing Library · JaCoCo ·
Docker · GitHub Actions

## Features

| Area | What it does |
| --- | --- |
| Auth | Spring Security form login, BCrypt password hashing, role-based route rules (`ADMIN` / `CUSTOMER`), CSRF protection, JSON login for API clients |
| Catalog | Admin create / edit / soft-delete of products; optimistic locking (`@Version`) rejects stale edits |
| Cart | Stock-checked add / update / remove, one line per product, ownership checks |
| Checkout | Transactional stock reservation that can't oversell, mock payment gateway, idempotent retries |
| Orders | Delivery lifecycle (`PENDING → SHIPPED → DELIVERED`, or `CANCELLED` with restock + refund), admin search by status, payment, customer and date range |
| API | `/api/v1/**` JSON endpoints with RFC 7807 errors and Swagger UI; catalog search by text and type |
| React app | Storefront and admin console at `/app/`, served by Spring Boot from the same WAR (see below) |

## How checkout works

```
POST /customer/checkout  or  POST /api/v1/checkout  (Idempotency-Key: <uuid>)
 │
 ├─ key already used by this customer? ──► return that order (no second charge)
 │
 ├─ TX 1 ─ UPDATE products SET quantity = quantity - n WHERE id = ? AND quantity >= n
 │         (products locked in id order); 0 rows updated ──► roll back (409, "not enough stock")
 │         insert order (payment PENDING); unique (customer_id, idempotency_key)
 │
 ├─ call payment gateway   ◄── outside any DB transaction, so no row locks are held
 │
 └─ TX 2 ─ success: order PAID, cart emptied
           decline: order FAILED + CANCELLED, stock released, cart kept (402)
```

* **No overselling:** the conditional `UPDATE` is atomic in the database. The test suite starts
  10 concurrent buyers for the last unit and checks that exactly one succeeds and the other nine get
  a clean out-of-stock error, on real MySQL in CI.
* **No deadlocks:** stock is reserved *before* the order rows are inserted. Inserting `order_items`
  first takes a shared lock on the product row (foreign-key check), and concurrent buyers then
  deadlock upgrading it to the exclusive lock the `UPDATE` needs. The MySQL test run caught this;
  H2 doesn't lock that way.
* **Idempotency:** the cart page renders a fresh key into the checkout form, and API clients send
  `Idempotency-Key`. A double-click, refresh or network retry returns the original order. If two
  requests with the same key race, the unique constraint lets only one insert succeed and the other
  returns the winner's order. The gateway gets a key derived from the order ID, so the provider
  also deduplicates the charge.
* **Crash safety:** a scheduled job releases stock held by checkouts whose payment never completed
  (`checkout.reservation-timeout`, default 15 minutes).

## Running locally

Requirements: JDK 21+, Maven, MySQL 8+ (or Docker).

```bash
cp .env.example .env          # set DB_PASSWORD and ADMIN_PASSWORD
docker compose up -d          # optional: starts MySQL on localhost:3306
mvn spring-boot:run
```

Open http://localhost:8080. Flyway creates or upgrades the schema on startup. An `admin` account is
created from `ADMIN_PASSWORD` if no admin exists. Customers sign up at `/users/register`.

**Test cards** (mock gateway, any future expiry and any CVC):

| Card | Result |
| --- | --- |
| `4242 4242 4242 4242` | Approved |
| `4000 0000 0000 0002` | Declined (`card_declined`) |
| `4000 0000 0000 9995` | Declined (`insufficient_funds`) |

### React app

Spring Boot serves the production build at http://localhost:8080/app/. `mvn package` builds it with
a project-local Node (frontend-maven-plugin), so the WAR is the only deployable. For front-end work,
run the Vite dev server, which proxies `/api` and `/users` to Spring Boot on port 8080:

```bash
cd frontend
npm install
npm run dev                   # http://localhost:5173/app/
npm test                      # Vitest + React Testing Library
```

The app uses the same session login as the JSP pages: form login with `Accept: application/json`,
the session cookie, and the `XSRF-TOKEN` cookie echoed back as `X-XSRF-TOKEN`. Checkout keeps one
`Idempotency-Key` per attempt and resends it when the outcome is unknown (network error or 5xx), so
retrying can't charge twice. Skip the front-end build for backend-only work with
`mvn verify -Dskip.installnodenpm -Dskip.npm`.

Card numbers are never stored or logged; only the last four digits are kept. The `PaymentGateway`
interface lets a real provider (e.g. Stripe, behind `payment.provider=stripe`) replace the mock
without changing callers.

## REST API

Swagger UI: http://localhost:8080/swagger-ui.html

| Method | Path | Role |
| --- | --- | --- |
| `GET` | `/api/v1/products?q=&type=&page=&size=` · `/api/v1/products/{id}` | public |
| `POST` | `/api/v1/auth/register` | public |
| `GET` | `/api/v1/me` | any |
| `GET` `POST` `PATCH` `DELETE` | `/api/v1/cart` · `/api/v1/cart/items/{id}` | customer |
| `POST` | `/api/v1/checkout` (header `Idempotency-Key`) → `201` new, `200` replay, `402` declined | customer |
| `GET` | `/api/v1/orders` · `/api/v1/orders/{id}` | customer |
| `POST` `PUT` `DELETE` | `/api/v1/admin/products/{id}` (`PUT` accepts `If-Match: <version>`) | admin |
| `GET` | `/api/v1/admin/orders?status=&paymentStatus=&customer=&from=&to=` | admin |
| `PATCH` | `/api/v1/admin/orders/{id}/status` | admin |

Authentication is session-based: `POST /users/login` with `Accept: application/json`. State-changing
requests send the `XSRF-TOKEN` cookie value back in the `X-XSRF-TOKEN` header.

## Project layout

```
src/main/java/com/orderflow/
├── OrderFlowApplication.java      entry point
├── web/          JSP page controllers (/users, /customer, /admin) + flash-message error handler
├── api/          REST controllers (/api/v1/**) + RFC 7807 error handler
├── service/      business logic: User, Product, Cart, Checkout, Order, Payment
├── repository/   Spring Data JPA repositories + Order/ProductSpecifications (dynamic filters)
├── model/        JPA entities and enums
├── dto/
│   ├── request/  validated input (forms and JSON bodies)
│   └── response/ JSON output shapes
├── payment/      PaymentGateway interface + MockPaymentGateway
├── security/     SecurityConfig, user details, login handlers, CSRF cookie filter
├── exception/    BusinessException and its subclasses (each maps to an HTTP status)
└── config/       MVC config, request logging, scheduling, startup data initializer

src/main/resources/
├── application.properties
└── db/migration/                  Flyway migrations V1..V3

src/main/webapp/WEB-INF/views/     JSP pages (login, register, main, customer/*, admin/*)

src/test/java/com/orderflow/   tests mirror the main packages; support/ has shared fixtures
src/test/resources/application-test.properties   H2 test database

frontend/src/
├── api/          typed fetch client (CSRF, RFC 7807 errors), endpoints, DTO types
├── auth/         session auth context and role-based route guard
├── pages/        catalog, product, cart, checkout, orders; admin/ products and orders
├── components/   layout and UI primitives
└── lib/          cart hook, idempotency-key policy, formatting
```

## Tests

```bash
mvn verify                    # 73 tests on H2; coverage report at target/site/jacoco/index.html
mvn verify -Dit.db=mysql      # the same tests on a real MySQL 8.4 container (Testcontainers, needs Docker)
cd frontend && npm test       # 18 front-end tests
```

Locally the backend tests use in-memory H2 (MySQL mode) with the same Flyway migrations as
production. CI runs them on real MySQL, plus the front-end lint, type check, tests and build, and
the Docker image build.

* **Unit tests:** cart rules, idempotency-key validation and replay, the order state machine,
  mock gateway behaviour.
* **Integration tests:** checkout success, decline and rollback; **concurrent buyers vs. last unit**;
  **concurrent double-submit with one key**; release of abandoned reservations; refund on cancel.
* **Security / web tests:** role rules, CSRF rejection, BCrypt storage, legacy password re-hash,
  GET-delete blocked, cart ownership.
* **API tests:** status codes, validation errors, idempotent `201`/`200`, `402` on decline.
* **JSP smoke test:** real embedded Tomcat over HTTP, covering the full customer journey, admin pages
  and output escaping (XSS).
* **React client contract test:** real HTTP calls that log in and write to the cart exactly the way
  the React client does (CSRF cookie and header, JSON login), plus SPA routing and cache headers.
* **Front-end tests:** the API client, checkout idempotency-key handling, decline and out-of-stock
  messages, cart stock limits, and route guards.
