// Mirrors the Spring Boot DTOs in com.orderflow.dto.response / request

export type Role = 'ADMIN' | 'CUSTOMER'
export type ProductType = 'ELECTRONICS' | 'BOOK'
export type DeliveryStatus = 'PENDING' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED'
export type PaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED'

export const PRODUCT_TYPES: ProductType[] = ['ELECTRONICS', 'BOOK']
export const DELIVERY_STATUSES: DeliveryStatus[] = ['PENDING', 'SHIPPED', 'DELIVERED', 'CANCELLED']
export const PAYMENT_STATUSES: PaymentStatus[] = ['PENDING', 'PAID', 'FAILED', 'REFUNDED']

// BigDecimal fields arrive as JSON numbers
export type Money = number

export interface User {
  id: number
  username: string
  email: string
  role: Role
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface Product {
  id: number
  name: string
  description: string
  type: ProductType
  quantity: number
  price: Money
  brandName: string
  version: number
}

export interface ProductInput {
  name: string
  description: string
  type: ProductType
  quantity: number
  price: Money
  brandName: string
}

export interface CartItem {
  id: number
  productId: number
  productName: string
  unitPrice: Money
  quantity: number
  availableStock: number
  subtotal: Money
}

export interface Cart {
  items: CartItem[]
  total: Money
}

export interface OrderItem {
  productId: number
  productName: string
  quantity: number
  priceAtOrder: Money
  subtotal: Money
}

export interface Order {
  id: number
  customer: string
  orderDate: string
  deliveryStatus: DeliveryStatus
  paymentStatus: PaymentStatus
  totalAmount: Money
  items: OrderItem[]
}

export interface CardInput {
  cardNumber: string
  expMonth: number
  expYear: number
  cvc: string
}

/** Demo card fields for the mock gateway, or a Stripe PaymentMethod id created by Stripe Elements. */
export type CheckoutPayment = CardInput | { paymentMethodId: string }

export interface PaymentConfig {
  provider: 'mock' | 'stripe'
  publishableKey: string | null
}

export interface RegisterInput {
  username: string
  email: string
  password: string
  confirmPassword: string
}

export interface OrderSearch {
  status?: DeliveryStatus
  paymentStatus?: PaymentStatus
  customer?: string
  from?: string
  to?: string
  page?: number
}
