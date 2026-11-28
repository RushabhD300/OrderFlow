# Load tests (k6)

Two scripts:

- **`catalog.js`** covers the read path (catalog listing, search and product pages) under constant concurrency.
- **`checkout.js`** is a flash sale. Many buyers race for a few units of one product, and every buyer double-clicks
  Pay, sending two simultaneous checkouts with the same `Idempotency-Key`. Afterwards the script reads the server's
  own data: units sold, paid orders and successful gateway charges must all be equal and never exceed the stock.
  It also checks that no buyer got two orders and that each double-click got one consistent answer. Any violation
  fails the run.

## Running them

Start the app against MySQL with demo data. Raise the rate limits, because every simulated buyer shares one IP:

```bash
DB_URL=jdbc:mysql://localhost:3306/orderflow DB_USERNAME=... DB_PASSWORD=... \
ADMIN_PASSWORD=admin-pass APP_DEMO_ENABLED=true DEMO_PASSWORD=demo-pass \
RATE_LIMIT_LOGIN=100000 RATE_LIMIT_REGISTER=100000 \
java -jar target/orderflow-0.0.1-SNAPSHOT.war

k6 run -e VUS=50 -e DURATION=60s load-tests/catalog.js
k6 run -e ADMIN_PASSWORD=admin-pass -e BUYERS=200 -e STOCK=50 load-tests/checkout.js
```

Add `-e DEBUG=1` to `checkout.js` to log both responses of every double-click. Add `SPRING_CACHE_TYPE=none` to the
app to measure the catalog without its cache.

## Results

**Setup:** Apple M3 (8 cores, 16 GB) running the app (Java 21, `-Xmx1g`, default Hikari pool of 10), MySQL 9.7
and k6 on the same machine. They compete for CPU, so treat absolute numbers as a floor for a dedicated server and
the relative numbers (cache on vs off) as the meaningful part. Measured on 2026-11-28.

### Catalog: 50 concurrent users, no think time, 60 s

| | Requests/s | p50 | p95 | p99 | Errors |
| --- | ---: | ---: | ---: | ---: | ---: |
| Caffeine cache on (default) | **19,473** | 1.6 ms | **7.0 ms** | 14.3 ms | 0 of 1,168,720 |
| Cache off (`SPRING_CACHE_TYPE=none`) | 4,450 | 8.7 ms | 23.1 ms | 83.7 ms | 0 of 267,589 |

With the cache on, throughput is **4.4×** higher and p95 latency **3.3×** lower.

### Flash sale: every buyer double-clicks Pay

| Run | Buyers | Stock | Reached checkout (double-clicked) | Units sold | Paid orders | Gateway charges | Oversold | Duplicate orders | Inconsistent double-clicks | Failed requests | Checkout p95 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 5 runs | 200 each | 50 each | 76–154 per run (594 total) | 50 each | 50 each | 50 each | 0 | 0 | 0 | 0 of 6,263 | 157–570 ms |
| 1 run | 500 | 100 | 327 | 100 | 100 | 100 | 0 | 0 | 0 | 0 of 3,169 | 885 ms |

1,500 buyers raced in total. 921 of them got the product into their cart before it sold out and double-clicked
Pay, which made 1,842 concurrent checkout requests. The rest were turned away at "add to cart". Exactly 350 units
were sold, and every unit matched exactly one paid order and one charge.

## Bugs these tests found

The first flash-sale runs on MySQL failed the "one consistent answer per double-click" check, and that exposed
two real races. Both are fixed and both now have regression tests:

1. **Sold out after buying the last unit.** The second submit waited on the product row lock, then saw stock 0
   and answered 409 to the buyer whose first submit had just bought the unit.
2. **"Your cart is empty" after paying.** The first submit finished and emptied the cart before the second one
   read it, so the second answered 400.

Checkout now replays the committed same-key order whenever reservation fails for one of those reasons. The
counts of units, orders and charges were always correct; the bug was the answer the customer saw.
