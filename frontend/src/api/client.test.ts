import { describe, expect, it } from 'vitest'
import { ApiError, request, toQuery } from './client'
import { json, mockApi, problem } from '../test/mockApi'

describe('request', () => {
  it('echoes the XSRF-TOKEN cookie on writes but not on reads', async () => {
    document.cookie = 'XSRF-TOKEN=abc%3D123; path=/'
    const api = mockApi({
      'GET /api/v1/cart': () => json({ items: [], total: 0 }),
      'POST /api/v1/cart/items': () => json({ items: [], total: 0 }),
    })

    await request('/api/v1/cart')
    await request('/api/v1/cart/items', { method: 'POST', body: { productId: 1, quantity: 1 } })

    expect(api.requests[0].headers.has('X-XSRF-TOKEN')).toBe(false)
    expect(api.requests[1].headers.get('X-XSRF-TOKEN')).toBe('abc=123')
    expect(api.requests[1].headers.get('Content-Type')).toBe('application/json')
  })

  it('fetches a CSRF cookie first when it has none', async () => {
    const api = mockApi({
      'GET /api/v1/products': () => {
        document.cookie = 'XSRF-TOKEN=fresh; path=/'
        return json({ content: [] })
      },
      'POST /api/v1/auth/register': () => json({ id: 1 }, 201),
    })

    await request('/api/v1/auth/register', { method: 'POST', body: {} })

    expect(api.requests.map((r) => r.path)).toEqual(['/api/v1/products', '/api/v1/auth/register'])
    expect(api.requests[1].headers.get('X-XSRF-TOKEN')).toBe('fresh')
  })

  it('turns RFC 7807 problems into ApiError with field errors and the order id', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockApi({
      'POST /api/v1/checkout': () => problem(402, 'Payment failed: card_declined', { orderId: 7 }),
      'POST /api/v1/auth/register': () => problem(400, 'Validation failed', { errors: { email: 'must be an email' } }),
    })

    const declined = await request('/api/v1/checkout', { method: 'POST', body: {} }).catch((e) => e)
    expect(declined).toBeInstanceOf(ApiError)
    expect(declined).toMatchObject({ status: 402, message: 'Payment failed: card_declined', orderId: 7 })

    const invalid = (await request('/api/v1/auth/register', { method: 'POST', body: {} }).catch((e) => e)) as ApiError
    expect(invalid.fieldErrors).toEqual({ email: 'must be an email' })
  })

  it('handles empty and non-JSON responses', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockApi({
      'DELETE /api/v1/admin/products/1': () => new Response(null, { status: 204 }),
      'GET /api/v1/me': () => new Response('<html>', { status: 403, headers: { 'Content-Type': 'text/html' } }),
    })

    await expect(request('/api/v1/admin/products/1', { method: 'DELETE' })).resolves.toBeUndefined()
    await expect(request('/api/v1/me')).rejects.toMatchObject({ status: 403, message: 'You do not have access to this.' })
  })
})

describe('toQuery', () => {
  it('drops empty values', () => {
    expect(toQuery({ q: 'lap top', type: '', page: 0, size: undefined })).toBe('?q=lap+top&page=0')
    expect(toQuery({})).toBe('')
  })
})
