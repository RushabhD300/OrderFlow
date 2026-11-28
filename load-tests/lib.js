import http from 'k6/http'
import { check, fail } from 'k6'

export const BASE = __ENV.BASE_URL || 'http://localhost:8080'

// Spring Security keeps the CSRF token in a readable cookie; writes echo it back as a header
export function csrfHeaders(extra = {}) {
  const jar = http.cookieJar()
  let token = jar.cookiesForURL(BASE)['XSRF-TOKEN']
  if (!token) {
    http.get(`${BASE}/api/v1/products?size=1`)
    token = jar.cookiesForURL(BASE)['XSRF-TOKEN']
  }
  return { 'X-XSRF-TOKEN': token ? token[0] : '', Accept: 'application/json', ...extra }
}

export function jsonHeaders(extra = {}) {
  return csrfHeaders({ 'Content-Type': 'application/json', ...extra })
}

// Same session login the React app uses
export function login(username, password) {
  const res = http.post(`${BASE}/users/login`, { username, password }, { headers: csrfHeaders(), tags: { name: 'login' } })
  if (!check(res, { 'logged in': (r) => r.status === 200 })) {
    fail(`login failed for ${username}: ${res.status} ${res.body}`)
  }
}

export function logout() {
  // Logout answers with a redirect to the login page
  http.post(`${BASE}/users/logout`, null, {
    headers: csrfHeaders(),
    redirects: 0,
    tags: { name: 'logout' },
    responseCallback: http.expectedStatuses(302),
  })
  http.cookieJar().clear(BASE)
}
