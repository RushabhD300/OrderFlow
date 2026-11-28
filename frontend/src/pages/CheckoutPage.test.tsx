import { beforeEach, describe, expect, it } from 'vitest'
import { Route } from 'react-router'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { CheckoutPage } from './CheckoutPage'
import { OrderDetailPage } from './OrderDetailPage'
import { customer, renderAt } from '../test/render'
import { json, mockApi, problem, type MockRequest } from '../test/mockApi'

const cart = {
  items: [{ id: 1, productId: 5, productName: 'Console', unitPrice: 499, quantity: 1, availableStock: 1, subtotal: 499 }],
  total: 499,
}
const order = {
  id: 42,
  customer: 'alice',
  orderDate: '2026-11-28T12:00:00',
  deliveryStatus: 'PENDING',
  paymentStatus: 'PAID',
  totalAmount: 499,
  items: [{ productId: 5, productName: 'Console', quantity: 1, priceAtOrder: 499, subtotal: 499 }],
}

async function fillCard(cardNumber = '4242 4242 4242 4242') {
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Card number'), cardNumber)
  await user.type(screen.getByLabelText('Month'), '12')
  await user.type(screen.getByLabelText('Year'), '2030')
  await user.type(screen.getByLabelText('CVC'), '123')
  return user
}

const renderCheckout = () =>
  renderAt(
    '/checkout',
    <>
      <Route path="/checkout" element={<CheckoutPage />} />
      <Route path="/orders/:id" element={<OrderDetailPage />} />
    </>,
  )

describe('CheckoutPage', () => {
  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
  })

  it('pays with an Idempotency-Key and shows the placed order', async () => {
    const api = mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json(cart),
      'GET /api/v1/payments/config': () => json({ provider: 'mock', publishableKey: null }),
      'POST /api/v1/checkout': () => json(order, 201),
      'GET /api/v1/orders/42': () => json(order),
    })
    renderCheckout()

    const user = await fillCard()
    await user.click(screen.getByRole('button', { name: 'Pay $499.00' }))

    expect(await screen.findByText('Thanks! Your order is placed and paid.')).toBeInTheDocument()
    const [checkout] = api.calls('POST /api/v1/checkout')
    expect(checkout.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(checkout.body).toEqual({ cardNumber: '4242 4242 4242 4242', expMonth: 12, expYear: 2030, cvc: '123' })
  })

  it('resends the same key after a network failure so a retry cannot charge twice', async () => {
    let attempts = 0
    const api = mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json(cart),
      'GET /api/v1/payments/config': () => json({ provider: 'mock', publishableKey: null }),
      'POST /api/v1/checkout': () => {
        attempts += 1
        if (attempts === 1) throw new TypeError('Failed to fetch')
        return json(order, 200)
      },
      'GET /api/v1/orders/42': () => json(order),
    })
    renderCheckout()

    const user = await fillCard()
    await user.click(screen.getByRole('button', { name: /Pay/ }))
    expect(await screen.findByText(/Submitting again is safe/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Pay/ }))

    await screen.findByText('Order #42')
    const keys = api.calls('POST /api/v1/checkout').map((r: MockRequest) => r.headers.get('Idempotency-Key'))
    expect(keys).toHaveLength(2)
    expect(keys[1]).toBe(keys[0])
  })

  it('explains a decline and uses a new key for the next card', async () => {
    const api = mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json(cart),
      'GET /api/v1/payments/config': () => json({ provider: 'mock', publishableKey: null }),
      'POST /api/v1/checkout': () => problem(402, 'Payment failed: card_declined', { orderId: 9 }),
    })
    renderCheckout()

    const user = await fillCard('4000 0000 0000 0002')
    await user.click(screen.getByRole('button', { name: /Pay/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Payment failed: card_declined')
    expect(screen.getByText('Your card was not charged. Try another card.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Pay/ }))
    await waitFor(() => expect(api.calls('POST /api/v1/checkout')).toHaveLength(2))
    const [first, second] = api.calls('POST /api/v1/checkout').map((r) => r.headers.get('Idempotency-Key'))
    expect(second).not.toBe(first)
  })

  it('tells the buyer when someone else got the last unit', async () => {
    mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json(cart),
      'GET /api/v1/payments/config': () => json({ provider: 'mock', publishableKey: null }),
      'POST /api/v1/checkout': () => problem(409, 'Not enough stock available for Console'),
    })
    renderCheckout()

    const user = await fillCard()
    await user.click(screen.getByRole('button', { name: /Pay/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Not enough stock available for Console')
    expect(screen.getByRole('link', { name: 'Review your cart' })).toBeInTheDocument()
  })

  it('tells the buyer when the payment is still being confirmed (202)', async () => {
    const pending = { ...order, paymentStatus: 'PENDING' }
    mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json(cart),
      'GET /api/v1/payments/config': () => json({ provider: 'mock', publishableKey: null }),
      'POST /api/v1/checkout': () => json(pending, 202),
      'GET /api/v1/orders/42': () => json(pending),
    })
    renderCheckout()

    const user = await fillCard()
    await user.click(screen.getByRole('button', { name: /Pay/ }))

    expect(await screen.findByText(/confirming the payment/)).toBeInTheDocument()
  })

  it('shows field errors from server-side validation', async () => {
    mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json(cart),
      'GET /api/v1/payments/config': () => json({ provider: 'mock', publishableKey: null }),
      'POST /api/v1/checkout': () => problem(400, 'Validation failed', { errors: { cvc: 'must be 3 or 4 digits' } }),
    })
    renderCheckout()

    const user = await fillCard()
    await user.click(screen.getByRole('button', { name: /Pay/ }))

    expect(await screen.findByText('must be 3 or 4 digits')).toBeInTheDocument()
  })
})
