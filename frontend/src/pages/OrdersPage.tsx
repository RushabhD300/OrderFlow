import { useState } from 'react'
import { Link } from 'react-router'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { orderApi } from '../api/endpoints'
import { Card, EmptyState, ErrorMessage, PageTitle, Pagination, Spinner, StatusBadge } from '../components/ui'
import { formatDateTime, formatMoney } from '../lib/format'

export function OrdersPage() {
  const [page, setPage] = useState(0)
  const orders = useQuery({
    queryKey: ['orders', page],
    queryFn: () => orderApi.mine(page),
    placeholderData: keepPreviousData,
  })

  return (
    <>
      <PageTitle>My orders</PageTitle>
      <ErrorMessage error={orders.error} />
      {orders.isPending ? (
        <Spinner />
      ) : orders.data?.content.length === 0 ? (
        <EmptyState>You haven't placed any orders yet.</EmptyState>
      ) : (
        <Card className="divide-y divide-stone-100 p-0">
          {orders.data?.content.map((order) => (
            <Link key={order.id} to={`/orders/${order.id}`} className="flex flex-wrap items-center gap-4 p-4 hover:bg-stone-50">
              <span className="font-medium">Order #{order.id}</span>
              <span className="text-sm text-stone-500">{formatDateTime(order.orderDate)}</span>
              <span className="flex flex-1 justify-end gap-2">
                <StatusBadge status={order.paymentStatus} />
                <StatusBadge status={order.deliveryStatus} />
              </span>
              <span className="w-24 text-right font-medium tabular-nums">{formatMoney(order.totalAmount)}</span>
            </Link>
          ))}
        </Card>
      )}
      {orders.data && <Pagination page={page} totalPages={orders.data.totalPages} onChange={setPage} />}
    </>
  )
}
