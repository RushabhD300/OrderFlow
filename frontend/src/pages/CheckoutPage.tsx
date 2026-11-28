import { useRef } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/client'
import { orderApi, paymentApi } from '../api/endpoints'
import type { CheckoutPayment } from '../api/types'
import { DemoCardForm } from '../checkout/DemoCardForm'
import { StripeCardForm } from '../checkout/StripeCardForm'
import { Button, Card, ErrorMessage, PageTitle, Spinner } from '../components/ui'
import { newCheckoutKey, shouldReuseKey } from '../lib/checkoutKey'
import { formatMoney } from '../lib/format'
import { CART_KEY, useCart } from '../lib/useCart'

export function CheckoutPage() {
  const { cart } = useCart()
  const config = useQuery({ queryKey: ['payment-config'], queryFn: paymentApi.config, staleTime: Infinity })
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  // Generated once per attempt and resent on retries; see checkoutKey.ts
  const idempotencyKey = useRef(newCheckoutKey())

  const checkout = useMutation({
    mutationFn: (payment: CheckoutPayment) => orderApi.checkout(payment, idempotencyKey.current),
    onSuccess: (order) => {
      queryClient.invalidateQueries({ queryKey: CART_KEY })
      queryClient.invalidateQueries({ queryKey: ['orders'] })
      navigate(`/orders/${order.id}`, { replace: true, state: { placed: true } })
    },
    onError: (error) => {
      if (!shouldReuseKey(error)) idempotencyKey.current = newCheckoutKey()
      // Stock may have changed; show the cart's current availability
      if (error instanceof ApiError && error.status === 409) queryClient.invalidateQueries({ queryKey: CART_KEY })
    },
  })

  if (cart.isPending || config.isPending) return <Spinner />
  if (cart.error || config.error) return <ErrorMessage error={cart.error ?? config.error} />
  if (cart.data.items.length === 0 && !checkout.isPending && !checkout.isSuccess) return <Navigate to="/cart" replace />

  const error = checkout.error
  const status = error instanceof ApiError ? error.status : undefined
  const payButton = (
    <Button type="submit" className="w-full" disabled={checkout.isPending}>
      {checkout.isPending ? 'Placing order…' : `Pay ${formatMoney(cart.data.total)}`}
    </Button>
  )
  const { provider, publishableKey } = config.data

  return (
    <>
      <PageTitle>Checkout</PageTitle>
      <div className="grid gap-6 lg:grid-cols-[1fr_320px]">
        <Card>
          {error && (
            <div className="mb-4 space-y-2">
              <ErrorMessage error={error} />
              {status === 402 && <p className="text-sm text-stone-600">Your card was not charged. Try another card.</p>}
              {status === 409 && (
                <p className="text-sm text-stone-600">
                  Someone bought the last one first.{' '}
                  <Link to="/cart" className="font-medium text-indigo-600 hover:underline">
                    Review your cart
                  </Link>
                </p>
              )}
              {status === undefined && (
                <p className="text-sm text-stone-600">
                  We couldn't confirm your order. Submitting again is safe: you won't be charged twice.
                </p>
              )}
            </div>
          )}
          {provider === 'stripe' && publishableKey ? (
            <StripeCardForm publishableKey={publishableKey} onPay={(payment) => checkout.mutate(payment)}>
              {payButton}
            </StripeCardForm>
          ) : (
            <DemoCardForm error={error} onPay={(card) => checkout.mutate(card)}>
              {payButton}
            </DemoCardForm>
          )}
        </Card>
        <Card className="h-fit">
          <h2 className="mb-3 font-semibold">Order summary</h2>
          <ul className="space-y-2 text-sm">
            {cart.data.items.map((item) => (
              <li key={item.id} className="flex justify-between gap-2">
                <span>
                  {item.productName} × {item.quantity}
                </span>
                <span className="tabular-nums">{formatMoney(item.subtotal)}</span>
              </li>
            ))}
          </ul>
          <div className="mt-4 flex justify-between border-t border-stone-100 pt-4 font-semibold">
            <span>Total</span>
            <span className="tabular-nums">{formatMoney(cart.data.total)}</span>
          </div>
        </Card>
      </div>
    </>
  )
}
