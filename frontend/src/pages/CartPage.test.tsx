import { beforeEach, describe, expect, it } from 'vitest'
import { Route } from 'react-router'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { CartPage } from './CartPage'
import { customer, renderAt } from '../test/render'
import { json, mockApi } from '../test/mockApi'

const item = (quantity: number, availableStock: number) => ({
  id: 1,
  productId: 5,
  productName: 'Keyboard',
  unitPrice: 89,
  quantity,
  availableStock,
  subtotal: 89 * quantity,
})

describe('CartPage', () => {
  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
  })

  it('updates quantities and caps them at available stock', async () => {
    const api = mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json({ items: [item(1, 2)], total: 89 }),
      'PATCH /api/v1/cart/items/1': (req) => {
        const quantity = (req.body as { quantity: number }).quantity
        return json({ items: [item(quantity, 2)], total: 89 * quantity })
      },
    })
    renderAt('/cart', <Route path="/cart" element={<CartPage />} />)
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Increase quantity' }))

    // Line subtotal and cart total both reflect the server's updated cart
    await waitFor(() => expect(screen.getAllByText('$178.00')).toHaveLength(2))
    expect(api.calls('PATCH /api/v1/cart/items/1')[0].body).toEqual({ quantity: 2 })
    await waitFor(() => expect(screen.getByRole('button', { name: 'Increase quantity' })).toBeDisabled())
    expect(screen.getByRole('link', { name: 'Checkout' })).toBeInTheDocument()
  })

  it('blocks checkout when stock dropped below the cart quantity', async () => {
    mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json({ items: [item(3, 1)], total: 267 }),
    })
    renderAt('/cart', <Route path="/cart" element={<CartPage />} />)

    expect(await screen.findByText('Only 1 available')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Checkout' })).not.toBeInTheDocument()
  })

  it('removes an item', async () => {
    const api = mockApi({
      'GET /api/v1/me': () => json(customer),
      'GET /api/v1/cart': () => json({ items: [item(1, 5)], total: 89 }),
      'DELETE /api/v1/cart/items/1': () => json({ items: [], total: 0 }),
    })
    renderAt('/cart', <Route path="/cart" element={<CartPage />} />)
    const user = userEvent.setup()

    const row = (await screen.findByText('Keyboard')).closest('div')!.parentElement!
    await user.click(within(row).getByRole('button', { name: 'Remove' }))

    expect(await screen.findByText(/Your cart is empty/)).toBeInTheDocument()
    expect(api.calls('DELETE /api/v1/cart/items/1')).toHaveLength(1)
  })
})
