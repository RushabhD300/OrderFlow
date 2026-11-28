import { vi } from 'vitest'

export interface MockRequest {
  method: string
  path: string
  url: URL
  headers: Headers
  body: unknown
}

type Handler = (req: MockRequest) => Response | Promise<Response>

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

export function problem(status: number, detail: string, extra: Record<string, unknown> = {}): Response {
  return new Response(JSON.stringify({ status, detail, ...extra }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

/**
 * Replaces fetch with a tiny router keyed by "METHOD /path" (query string ignored). Every request
 * is recorded so tests can assert on headers such as Idempotency-Key and X-XSRF-TOKEN.
 * Unmatched requests fail loudly instead of hanging.
 */
export function mockApi(routes: Record<string, Handler>) {
  const requests: MockRequest[] = []
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = new URL(String(input), 'http://localhost')
    const method = (init.method ?? 'GET').toUpperCase()
    const raw = init.body
    const body = typeof raw === 'string' ? JSON.parse(raw) : raw instanceof URLSearchParams ? Object.fromEntries(raw) : undefined
    const req: MockRequest = { method, path: url.pathname, url, headers: new Headers(init.headers), body }
    requests.push(req)
    const handler = routes[`${method} ${url.pathname}`]
    if (!handler) throw new Error(`Unmocked request: ${method} ${url.pathname}`)
    return handler(req)
  })
  vi.stubGlobal('fetch', fetchMock)
  return { requests, calls: (key: string) => requests.filter((r) => `${r.method} ${r.path}` === key) }
}
