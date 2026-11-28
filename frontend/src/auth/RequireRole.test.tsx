import { describe, expect, it } from 'vitest'
import { Route } from 'react-router'
import { screen } from '@testing-library/react'
import { RequireRole } from './RequireRole'
import { admin, customer, renderAt } from '../test/render'
import { json, mockApi } from '../test/mockApi'

const routes = (
  <>
    <Route path="/orders" element={<RequireRole role="CUSTOMER"><p>my orders</p></RequireRole>} />
    <Route path="/login" element={<p>login page</p>} />
    <Route path="/" element={<p>catalog</p>} />
  </>
)

describe('RequireRole', () => {
  it('sends anonymous visitors to log in', async () => {
    mockApi({ 'GET /api/v1/me': () => new Response(null, { status: 401 }) })
    renderAt('/orders', routes)
    expect(await screen.findByText('login page')).toBeInTheDocument()
  })

  it('lets the right role through', async () => {
    mockApi({ 'GET /api/v1/me': () => json(customer) })
    renderAt('/orders', routes)
    expect(await screen.findByText('my orders')).toBeInTheDocument()
  })

  it('sends other roles to the catalog', async () => {
    mockApi({ 'GET /api/v1/me': () => json(admin) })
    renderAt('/orders', routes)
    expect(await screen.findByText('catalog')).toBeInTheDocument()
  })
})
