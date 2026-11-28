import { request, toQuery } from './client'
import type {
  Cart,
  CheckoutPayment,
  DeliveryStatus,
  Order,
  OrderSearch,
  Page,
  PaymentConfig,
  Product,
  ProductInput,
  ProductType,
  RegisterInput,
  User,
} from './types'

export const authApi = {
  me: () => request<User>('/api/v1/me'),
  // Spring Security form login; Accept: application/json makes it answer with a status code instead of a redirect
  login: (username: string, password: string) =>
    request<{ id: number; username: string; role: User['role'] }>('/users/login', {
      method: 'POST',
      body: new URLSearchParams({ username, password }),
    }),
  logout: () => request<void>('/users/logout', { method: 'POST' }),
  register: (input: RegisterInput) => request<User>('/api/v1/auth/register', { method: 'POST', body: input }),
}

export const productApi = {
  list: (params: { q?: string; type?: ProductType | ''; page?: number; size?: number }) =>
    request<Page<Product>>(`/api/v1/products${toQuery(params)}`),
  get: (id: number) => request<Product>(`/api/v1/products/${id}`),
}

export const paymentApi = {
  config: () => request<PaymentConfig>('/api/v1/payments/config'),
}

export const cartApi = {
  get: () => request<Cart>('/api/v1/cart'),
  add: (productId: number, quantity: number) =>
    request<Cart>('/api/v1/cart/items', { method: 'POST', body: { productId, quantity } }),
  update: (itemId: number, quantity: number) =>
    request<Cart>(`/api/v1/cart/items/${itemId}`, { method: 'PATCH', body: { quantity } }),
  remove: (itemId: number) => request<Cart>(`/api/v1/cart/items/${itemId}`, { method: 'DELETE' }),
}

export const orderApi = {
  // The same Idempotency-Key on a retry returns the original order instead of charging again
  checkout: (payment: CheckoutPayment, idempotencyKey: string) =>
    request<Order>('/api/v1/checkout', {
      method: 'POST',
      body: payment,
      headers: { 'Idempotency-Key': idempotencyKey },
    }),
  mine: (page = 0) => request<Page<Order>>(`/api/v1/orders${toQuery({ page, size: 10 })}`),
  get: (id: number) => request<Order>(`/api/v1/orders/${id}`),
}

export const adminApi = {
  createProduct: (input: ProductInput) =>
    request<Product>('/api/v1/admin/products', { method: 'POST', body: input }),
  // If-Match makes the server reject the edit if someone else changed the product since we loaded it
  updateProduct: (id: number, input: ProductInput, version: number) =>
    request<Product>(`/api/v1/admin/products/${id}`, {
      method: 'PUT',
      body: input,
      headers: { 'If-Match': String(version) },
    }),
  deleteProduct: (id: number) => request<void>(`/api/v1/admin/products/${id}`, { method: 'DELETE' }),
  searchOrders: (search: OrderSearch) =>
    request<Page<Order>>(`/api/v1/admin/orders${toQuery({ ...search, size: 20 })}`),
  updateOrderStatus: (id: number, status: DeliveryStatus) =>
    request<Order>(`/api/v1/admin/orders/${id}/status`, { method: 'PATCH', body: { status } }),
}
