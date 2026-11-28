// Read path: catalog listing, search and product pages under concurrent load.
// k6 run -e VUS=50 -e DURATION=60s load-tests/catalog.js
import http from 'k6/http'
import { check } from 'k6'
import { BASE } from './lib.js'

const TERMS = ['keyboard', 'monitor', 'book', 'acme', 'spring', 'mouse', 'zzz-no-match']

export const options = {
  scenarios: {
    browse: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 50),
      duration: __ENV.DURATION || '60s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:list}': ['p(95)<250'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
}

export function setup() {
  const page = http.get(`${BASE}/api/v1/products?size=100`).json()
  if (!page.content.length) throw new Error('No products: start the app with APP_DEMO_ENABLED=true')
  return { ids: page.content.map((p) => p.id) }
}

export default function ({ ids }) {
  const pick = (list) => list[Math.floor(Math.random() * list.length)]

  const list = http.get(`${BASE}/api/v1/products?page=0&size=12`, { tags: { name: 'list' } })
  check(list, { 'list 200': (r) => r.status === 200 })

  const search = http.get(`${BASE}/api/v1/products?q=${pick(TERMS)}`, { tags: { name: 'search' } })
  check(search, { 'search 200': (r) => r.status === 200 })

  const product = http.get(`${BASE}/api/v1/products/${pick(ids)}`, { tags: { name: 'product' } })
  check(product, { 'product 200': (r) => r.status === 200 })
}
