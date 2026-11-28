import type { Order } from '../api/types'
import { formatDateTime, formatMoney } from '../lib/format'
import { Card, StatusBadge } from './ui'

export function OrderSummary({ order }: { order: Order }) {
  return (
    <Card>
      <div className="flex flex-wrap items-center gap-3">
        <h2 className="text-lg font-semibold">Order #{order.id}</h2>
        <StatusBadge status={order.paymentStatus} />
        <StatusBadge status={order.deliveryStatus} />
        <span className="ml-auto text-sm text-stone-500">{formatDateTime(order.orderDate)}</span>
      </div>
      <table className="mt-4 w-full text-sm">
        <thead className="text-left text-stone-500">
          <tr>
            <th className="py-2 font-medium">Item</th>
            <th className="py-2 text-right font-medium">Qty</th>
            <th className="py-2 text-right font-medium">Price</th>
            <th className="py-2 text-right font-medium">Subtotal</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-stone-100">
          {order.items.map((item) => (
            <tr key={item.productId}>
              <td className="py-2">{item.productName}</td>
              <td className="py-2 text-right tabular-nums">{item.quantity}</td>
              <td className="py-2 text-right tabular-nums">{formatMoney(item.priceAtOrder)}</td>
              <td className="py-2 text-right tabular-nums">{formatMoney(item.subtotal)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="font-semibold">
            <td className="pt-3" colSpan={3}>
              Total
            </td>
            <td className="pt-3 text-right tabular-nums">{formatMoney(order.totalAmount)}</td>
          </tr>
        </tfoot>
      </table>
    </Card>
  )
}
