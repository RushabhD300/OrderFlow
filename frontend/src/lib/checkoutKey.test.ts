import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/client'
import { shouldReuseKey } from './checkoutKey'

describe('shouldReuseKey', () => {
  it('keeps the key when the outcome is unknown', () => {
    expect(shouldReuseKey(new TypeError('Failed to fetch'))).toBe(true)
    expect(shouldReuseKey(new ApiError(503, 'unavailable'))).toBe(true)
  })

  it('uses a new key after a definite answer from the server', () => {
    expect(shouldReuseKey(new ApiError(402, 'declined'))).toBe(false)
    expect(shouldReuseKey(new ApiError(409, 'out of stock'))).toBe(false)
    expect(shouldReuseKey(new ApiError(400, 'invalid'))).toBe(false)
  })
})
