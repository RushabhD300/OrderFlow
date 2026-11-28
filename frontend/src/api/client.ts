/**
 * Thin fetch wrapper for the Spring Boot API.
 *
 * Auth is the server's session cookie. Spring Security's CookieCsrfTokenRepository puts the CSRF
 * token in a readable XSRF-TOKEN cookie; every state-changing request echoes it back in the
 * X-XSRF-TOKEN header. Errors are RFC 7807 problem+json bodies, surfaced as ApiError.
 */

export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>
  readonly orderId?: number

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}, orderId?: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
    this.orderId = orderId
  }
}

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS'])

export function readCsrfToken(): string | undefined {
  const cookie = document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='))
  return cookie ? decodeURIComponent(cookie.slice('XSRF-TOKEN='.length)) : undefined
}

// The server sets the cookie on any response; make one cheap call if we don't have it yet
async function ensureCsrfToken(): Promise<string | undefined> {
  const existing = readCsrfToken()
  if (existing) return existing
  await fetch('/api/v1/products?size=1', { credentials: 'same-origin' })
  return readCsrfToken()
}

const FALLBACK_MESSAGES: Record<number, string> = {
  401: 'Please log in to continue.',
  403: 'You do not have access to this.',
  404: 'Not found.',
  429: 'Too many requests. Please wait a moment and try again.',
}

async function toApiError(res: Response): Promise<ApiError> {
  let body: Record<string, unknown> = {}
  try {
    body = await res.json()
  } catch {
    // Not JSON (e.g. an HTML error page); fall back to the status code
  }
  const message =
    (typeof body.detail === 'string' && body.detail) ||
    (typeof body.error === 'string' && res.status === 401 && body.error) ||
    FALLBACK_MESSAGES[res.status] ||
    (res.status >= 500 ? 'Something went wrong on our side. Please try again.' : `Request failed (${res.status})`)
  const fieldErrors = (body.errors as Record<string, string> | undefined) ?? {}
  const orderId = typeof body.orderId === 'number' ? body.orderId : undefined
  return new ApiError(res.status, message, fieldErrors, orderId)
}

export interface RequestOptions {
  method?: string
  body?: unknown
  headers?: Record<string, string>
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET'
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')

  if (!SAFE_METHODS.has(method)) {
    const token = await ensureCsrfToken()
    if (token) headers.set('X-XSRF-TOKEN', token)
  }

  let body: BodyInit | undefined
  if (options.body instanceof URLSearchParams) {
    body = options.body
  } else if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(options.body)
  }

  const res = await fetch(path, { method, headers, body, credentials: 'same-origin' })
  if (!res.ok) throw await toApiError(res)
  if (res.status === 204 || res.headers.get('Content-Length') === '0') return undefined as T

  const contentType = res.headers.get('Content-Type') ?? ''
  return (contentType.includes('json') ? res.json() : undefined) as Promise<T>
}

export function toQuery(params: Record<string, string | number | undefined | null>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') search.set(key, String(value))
  }
  const query = search.toString()
  return query ? `?${query}` : ''
}
