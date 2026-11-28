// Write path: a flash sale. BUYERS customers race for STOCK units of one product, and every buyer
// double-clicks Pay (two simultaneous checkouts with the same Idempotency-Key). Afterwards the
// server's own data is checked: units sold never exceed stock, and no buyer got two orders.
//
// k6 run -e ADMIN_PASSWORD=... -e BUYERS=200 -e STOCK=50 load-tests/checkout.js
// The app's rate limits must be raised for the run (all buyers share one IP), e.g.
// RATE_LIMIT_LOGIN=100000 RATE_LIMIT_REGISTER=100000.
import http from 'k6/http'
import { check, sleep } from 'k6'
import exec from 'k6/execution'
import { Counter, Trend } from 'k6/metrics'
import { BASE, csrfHeaders, jsonHeaders, login, logout } from './lib.js'

const BUYERS = Number(__ENV.BUYERS || 200)
const STOCK = Number(__ENV.STOCK || 50)
const PASSWORD = 'load-test-password'

const checkoutDuration = new Trend('checkout_duration', true)
const reachedCheckout = new Counter('buyers_reached_checkout')
const ordersPaid = new Counter('orders_paid')
const soldOut = new Counter('sold_out_responses')
const duplicateOrders = new Counter('duplicate_orders')
const inconsistentTwins = new Counter('inconsistent_double_submits')
const oversoldUnits = new Counter('oversold_units')
const unexpected = new Counter('unexpected_responses')

http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409))

export const options = {
  setupTimeout: '5m',
  scenarios: {
    flash_sale: { executor: 'per-vu-iterations', vus: BUYERS, iterations: 1, maxDuration: '3m' },
  },
  thresholds: {
    oversold_units: ['count==0'],
    duplicate_orders: ['count==0'],
    unexpected_responses: ['count==0'],
    inconsistent_double_submits: ['count==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
}

export function setup() {
  // Init code runs once per VU, so the run id must come from setup to be shared
  const RUN = __ENV.RUN_ID || String(Date.now())
  login('admin', __ENV.ADMIN_PASSWORD)
  const before = serverCounts()
  const product = http.post(
    `${BASE}/api/v1/admin/products`,
    JSON.stringify({
      name: `Flash Sale ${RUN}`,
      description: 'Load test product',
      type: 'ELECTRONICS',
      quantity: STOCK,
      price: 99.0,
      brandName: 'k6',
    }),
    { headers: jsonHeaders() },
  ).json()
  logout()

  for (let i = 0; i < BUYERS; i++) {
    const res = http.post(
      `${BASE}/api/v1/auth/register`,
      JSON.stringify({ username: `b${RUN}-${i}`, email: `b${RUN}-${i}@load.test`, password: PASSWORD, confirmPassword: PASSWORD }),
      { headers: jsonHeaders(), tags: { name: 'register' } },
    )
    if (res.status !== 201) throw new Error(`register failed: ${res.status} ${res.body}`)
  }
  return { productId: product.id, run: RUN, before }
}

// Paid orders and successful gateway charges as the server reports them (needs an admin session)
function serverCounts() {
  const paid = http.get(`${BASE}/api/v1/admin/orders?paymentStatus=PAID&size=1`, { headers: csrfHeaders() }).json()
  const metrics = http.get(`${BASE}/actuator/prometheus`, { headers: { Accept: 'text/plain' } }).body
  const charges = metrics.match(/orderflow_payment_gateway_seconds_count\{[^}]*result="success"[^}]*\} ([\d.]+)/)
  return { paidOrders: paid.totalElements, charges: charges ? Number(charges[1]) : 0 }
}

export default function ({ productId, run: RUN }) {
  const i = exec.vu.idInTest - 1
  login(`b${RUN}-${i}`, PASSWORD)

  const added = http.post(`${BASE}/api/v1/cart/items`, JSON.stringify({ productId, quantity: 1 }), {
    headers: jsonHeaders(),
    tags: { name: 'add_to_cart' },
  })
  if (added.status !== 200) {
    // Stock already gone before this buyer reached the cart
    if (added.status === 400 || added.status === 409) soldOut.add(1)
    else unexpected.add(1)
    return
  }

  // The double-click: two concurrent checkouts with one key
  reachedCheckout.add(1)
  const key = `k-${RUN}-${i}`
  const request = {
    method: 'POST',
    url: `${BASE}/api/v1/checkout`,
    body: JSON.stringify({ cardNumber: '4242424242424242', expMonth: 12, expYear: 2099, cvc: '123' }),
    params: { headers: jsonHeaders({ 'Idempotency-Key': key }), tags: { name: 'checkout' } },
  }
  const [a, b] = http.batch([request, request])
  for (const r of [a, b]) {
    checkoutDuration.add(r.timings.duration)
    if (![200, 201, 409].includes(r.status)) unexpected.add(1)
  }

  if (__ENV.DEBUG) console.log(`buyer ${i}: ${a.status} ${b.status} ${a.body.slice(0, 120)} | ${b.body.slice(0, 120)}`)
  const ok = [a, b].filter((r) => r.status === 200 || r.status === 201)
  if (ok.length === 2 && ok[0].json('id') !== ok[1].json('id')) duplicateOrders.add(1)
  if (ok.length === 1) inconsistentTwins.add(1) // one tab says paid, the other says sold out
  if (ok.length > 0) ordersPaid.add(1)
  else soldOut.add(1)

  check(null, { 'double submit got one consistent answer': () => ok.length !== 1 })
}

export function teardown({ productId, before }) {
  login('admin', __ENV.ADMIN_PASSWORD)
  const after = serverCounts()
  sleep(6) // let the 5-second catalog cache expire before reading stock
  const product = http.get(`${BASE}/api/v1/products/${productId}`).json()
  logout()

  const unitsSold = STOCK - product.quantity
  const paidOrders = after.paidOrders - before.paidOrders
  const charges = after.charges - before.charges
  console.log(`stock ${STOCK} | units sold ${unitsSold} | remaining ${product.quantity} | paid orders ${paidOrders} | gateway charges ${charges}`)

  // Every unit sold must be exactly one paid order and exactly one charge, and never more than the stock
  if (product.quantity < 0 || unitsSold > STOCK) oversoldUnits.add(Math.max(1, unitsSold - STOCK))
  if (paidOrders !== unitsSold || charges !== paidOrders) {
    console.error(`mismatch: units sold ${unitsSold}, paid orders ${paidOrders}, charges ${charges}`)
    duplicateOrders.add(Math.max(1, charges - unitsSold))
  }
}
