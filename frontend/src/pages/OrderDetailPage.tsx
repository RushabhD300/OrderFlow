import { Link, useLocation, useParams } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { orderApi } from '../api/endpoints'
import { OrderSummary } from '../components/OrderSummary'
import { ErrorMessage, Spinner } from '../components/ui'

export function OrderDetailPage() {
  const id = Number(useParams().id)
  const placed = (useLocation().state as { placed?: boolean } | null)?.placed
  const order = useQuery({ queryKey: ['orders', 'detail', id], queryFn: () => orderApi.get(id) })

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Link to="/orders" className="text-sm text-stone-500 hover:text-stone-800">
        ← All orders
      </Link>
      {placed && (
        <p role="status" className="rounded-md bg-emerald-50 px-4 py-3 text-emerald-800">
          Thanks! Your order is placed and paid.
        </p>
      )}
      <ErrorMessage error={order.error} />
      {order.isPending ? <Spinner /> : order.data && <OrderSummary order={order.data} />}
    </div>
  )
}
