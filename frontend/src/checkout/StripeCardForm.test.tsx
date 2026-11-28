import { describe, expect, it, vi } from 'vitest'
import { Route } from 'react-router'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { CheckoutPage } from '../pages/CheckoutPage'
import { customer, renderAt } from '../test/render'
import { json, mockApi } from '../test/mockApi'

const createPaymentMethod = vi.fn()

// Stand-ins for Stripe's iframe-based SDK; the real one needs network access and a browser
vi.mock('@stripe/stripe-js', () => ({ loadStripe: vi.fn(() => Promise.resolve({})) }))
vi.mock('@stripe/react-stripe-js', () => ({
  Elements: ({ children }: { children: ReactNode }) => <>{children}</>,
  CardElement: () => <div data-testid="stripe-card" />,
  useStripe: () => ({ createPaymentMethod }),
  useElements: () => ({ getElement: () => ({}) }),
}))

const cart = {
  items: [{ id: 1, productId: 5, productName: 'Console', unitPrice: 499, quantity: 1, availableStock: 1, subtotal: 499 }],
  total: 499,
}

function renderStripeCheckout() {
  document.cookie = 'XSRF-TOKEN=t; path=/'
  return mockApi({
    'GET /api/v1/me': () => json(customer),
    'GET /api/v1/cart': () => json(cart),
    'GET /api/v1/payments/config': () => json({ provider: 'stripe', publishableKey: 'pk_test_123' }),
    'POST /api/v1/checkout': () => json({ id: 42 }, 201),
  })
}

describe('Checkout with Stripe Elements', () => {
  it('sends only the PaymentMethod id, never card details', async () => {
    createPaymentMethod.mockResolvedValue({ paymentMethod: { id: 'pm_123' } })
    const api = renderStripeCheckout()
    renderAt('/checkout', <Route path="/checkout" element={<CheckoutPage />} />)

    expect(await screen.findByTestId('stripe-card')).toBeInTheDocument()
    expect(screen.queryByLabelText('Card number')).not.toBeInTheDocument()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Pay $499.00' }))

    await waitFor(() => expect(api.calls('POST /api/v1/checkout')).toHaveLength(1))
    expect(api.calls('POST /api/v1/checkout')[0].body).toEqual({ paymentMethodId: 'pm_123' })
  })

  it('shows Stripe card errors without calling the server', async () => {
    createPaymentMethod.mockResolvedValue({ error: { message: 'Your card number is incomplete.' } })
    const api = renderStripeCheckout()
    renderAt('/checkout', <Route path="/checkout" element={<CheckoutPage />} />)

    await userEvent.setup().click(await screen.findByRole('button', { name: /Pay/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Your card number is incomplete.')
    expect(api.calls('POST /api/v1/checkout')).toHaveLength(0)
  })
})
