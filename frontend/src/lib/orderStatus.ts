import type { DeliveryStatus } from '../api/types'

// Mirrors DeliveryStatus.canTransitionTo on the server, which stays the source of truth
const NEXT: Record<DeliveryStatus, DeliveryStatus[]> = {
  PENDING: ['SHIPPED', 'DELIVERED', 'CANCELLED'],
  SHIPPED: ['DELIVERED'],
  DELIVERED: [],
  CANCELLED: [],
}

export const nextStatuses = (status: DeliveryStatus) => NEXT[status]
