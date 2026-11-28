import { useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { adminApi } from '../../api/endpoints'
import {
  DELIVERY_STATUSES,
  PAYMENT_STATUSES,
  type DeliveryStatus,
  type Order,
  type OrderSearch,
  type PaymentStatus,
} from '../../api/types'
import { Card, EmptyState, ErrorMessage, Field, Input, PageTitle, Pagination, Select, Spinner, StatusBadge } from '../../components/ui'
import { formatDateTime, formatMoney, titleCase } from '../../lib/format'
import { nextStatuses } from '../../lib/orderStatus'

export function AdminOrdersPage() {
  const queryClient = useQueryClient()
  const [filters, setFilters] = useState<OrderSearch>({})
  const [page, setPage] = useState(0)

  const orders = useQuery({
    queryKey: ['admin-orders', filters, page],
    queryFn: () => adminApi.searchOrders({ ...filters, page }),
    placeholderData: keepPreviousData,
  })

  const updateStatus = useMutation({
    mutationFn: ({ id, status }: { id: number; status: DeliveryStatus }) => adminApi.updateOrderStatus(id, status),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['admin-orders'] }),
  })

  const setFilter = (key: keyof OrderSearch) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
    setFilters((f) => ({ ...f, [key]: e.target.value || undefined }))
    setPage(0)
  }

  return (
    <>
      <PageTitle>Orders</PageTitle>
      <Card className="mb-6">
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          <Field label="Delivery">
            <Select value={filters.status ?? ''} onChange={setFilter('status')}>
              <option value="">Any</option>
              {DELIVERY_STATUSES.map((s: DeliveryStatus) => (
                <option key={s} value={s}>
                  {titleCase(s)}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Payment">
            <Select value={filters.paymentStatus ?? ''} onChange={setFilter('paymentStatus')}>
              <option value="">Any</option>
              {PAYMENT_STATUSES.map((s: PaymentStatus) => (
                <option key={s} value={s}>
                  {titleCase(s)}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Customer">
            <Input placeholder="Username" value={filters.customer ?? ''} onChange={setFilter('customer')} />
          </Field>
          <Field label="From">
            <Input type="date" value={filters.from ?? ''} onChange={setFilter('from')} />
          </Field>
          <Field label="To">
            <Input type="date" value={filters.to ?? ''} onChange={setFilter('to')} />
          </Field>
        </div>
      </Card>

      <ErrorMessage error={orders.error ?? updateStatus.error} />
      {orders.isPending ? (
        <Spinner />
      ) : orders.data?.content.length === 0 ? (
        <EmptyState>No orders match these filters.</EmptyState>
      ) : (
        <Card className="overflow-x-auto p-0">
          <table className="w-full text-sm">
            <thead className="border-b border-stone-200 text-left text-stone-500">
              <tr>
                <th className="px-4 py-3 font-medium">Order</th>
                <th className="px-4 py-3 font-medium">Customer</th>
                <th className="px-4 py-3 font-medium">Placed</th>
                <th className="px-4 py-3 font-medium">Payment</th>
                <th className="px-4 py-3 text-right font-medium">Total</th>
                <th className="px-4 py-3 font-medium">Delivery</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-stone-100">
              {orders.data?.content.map((order) => (
                <OrderRow
                  key={order.id}
                  order={order}
                  updating={updateStatus.isPending && updateStatus.variables?.id === order.id}
                  onStatusChange={(status) => updateStatus.mutate({ id: order.id, status })}
                />
              ))}
            </tbody>
          </table>
        </Card>
      )}
      {orders.data && <Pagination page={page} totalPages={orders.data.totalPages} onChange={setPage} />}
    </>
  )
}

function OrderRow({
  order,
  updating,
  onStatusChange,
}: {
  order: Order
  updating: boolean
  onStatusChange: (status: DeliveryStatus) => void
}) {
  // Failed payments are already cancelled, and an order whose payment is in flight belongs to checkout
  const allowed = order.paymentStatus === 'PAID' ? nextStatuses(order.deliveryStatus) : []

  return (
    <tr>
      <td className="px-4 py-3 font-medium">#{order.id}</td>
      <td className="px-4 py-3">{order.customer}</td>
      <td className="px-4 py-3 text-stone-500">{formatDateTime(order.orderDate)}</td>
      <td className="px-4 py-3">
        <StatusBadge status={order.paymentStatus} />
      </td>
      <td className="px-4 py-3 text-right tabular-nums">{formatMoney(order.totalAmount)}</td>
      <td className="px-4 py-3">
        {allowed.length === 0 ? (
          <StatusBadge status={order.deliveryStatus} />
        ) : (
          <select
            aria-label={`Delivery status for order ${order.id}`}
            className="rounded-md border border-stone-300 bg-white px-2 py-1 text-sm"
            value={order.deliveryStatus}
            disabled={updating}
            onChange={(e) => onStatusChange(e.target.value as DeliveryStatus)}
          >
            <option value={order.deliveryStatus}>{titleCase(order.deliveryStatus)}</option>
            {allowed.map((s) => (
              <option key={s} value={s}>
                {titleCase(s)}
              </option>
            ))}
          </select>
        )}
      </td>
    </tr>
  )
}
