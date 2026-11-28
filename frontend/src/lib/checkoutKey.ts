import { ApiError } from '../api/client'

/**
 * One Idempotency-Key per checkout attempt.
 *
 * Keep the key when the outcome is unknown (network failure, timeout, 5xx): resending it lets
 * the server return the original order instead of charging twice. Use a new key once the server
 * has given a definite answer (declined, out of stock, invalid card), because the server
 * remembers that answer for the old key.
 */
export function shouldReuseKey(error: unknown): boolean {
  if (error instanceof ApiError) return error.status >= 500
  return true
}

export function newCheckoutKey(): string {
  return crypto.randomUUID()
}
