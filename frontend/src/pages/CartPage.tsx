import { Link } from 'react-router'
import { Button, Card, EmptyState, ErrorMessage, PageTitle, Spinner } from '../components/ui'
import { formatMoney } from '../lib/format'
import { useCart } from '../lib/useCart'

export function CartPage() {
  const { cart, update, remove } = useCart()

  if (cart.isPending) return <Spinner />
  if (cart.error) return <ErrorMessage error={cart.error} />
  const { items, total } = cart.data
  const overStock = items.some((item) => item.quantity > item.availableStock)
  const busy = update.isPending || remove.isPending

  return (
    <>
      <PageTitle>Your cart</PageTitle>
      <ErrorMessage error={update.error ?? remove.error} />
      {items.length === 0 ? (
        <EmptyState>
          Your cart is empty.{' '}
          <Link to="/" className="font-medium text-indigo-600 hover:underline">
            Browse products
          </Link>
        </EmptyState>
      ) : (
        <div className="grid gap-6 lg:grid-cols-[1fr_320px]">
          <Card className="divide-y divide-stone-100 p-0">
            {items.map((item) => (
              <div key={item.id} className="flex flex-wrap items-center gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <Link to={`/products/${item.productId}`} className="font-medium hover:underline">
                    {item.productName}
                  </Link>
                  <p className="text-sm text-stone-500">{formatMoney(item.unitPrice)} each</p>
                  {item.quantity > item.availableStock && (
                    <p className="text-sm text-amber-700">Only {item.availableStock} available</p>
                  )}
                </div>
                <div className="flex items-center gap-2" aria-label={`Quantity of ${item.productName}`}>
                  <Button
                    variant="secondary"
                    className="px-3"
                    aria-label="Decrease quantity"
                    disabled={busy}
                    onClick={() => update.mutate({ itemId: item.id, quantity: item.quantity - 1 })}
                  >
                    −
                  </Button>
                  <span className="w-8 text-center tabular-nums">{item.quantity}</span>
                  <Button
                    variant="secondary"
                    className="px-3"
                    aria-label="Increase quantity"
                    disabled={busy || item.quantity >= item.availableStock}
                    onClick={() => update.mutate({ itemId: item.id, quantity: item.quantity + 1 })}
                  >
                    +
                  </Button>
                </div>
                <span className="w-24 text-right font-medium tabular-nums">{formatMoney(item.subtotal)}</span>
                <Button variant="danger" disabled={busy} onClick={() => remove.mutate(item.id)}>
                  Remove
                </Button>
              </div>
            ))}
          </Card>
          <Card className="h-fit">
            <div className="flex justify-between text-lg font-semibold">
              <span>Total</span>
              <span className="tabular-nums">{formatMoney(total)}</span>
            </div>
            {overStock ? (
              <p className="mt-4 text-sm text-amber-700">Reduce quantities to what's in stock to check out.</p>
            ) : (
              <Link
                to="/checkout"
                className="mt-4 block rounded-md bg-indigo-600 px-4 py-2 text-center text-sm font-medium text-white hover:bg-indigo-700"
              >
                Checkout
              </Link>
            )}
          </Card>
        </div>
      )}
    </>
  )
}
