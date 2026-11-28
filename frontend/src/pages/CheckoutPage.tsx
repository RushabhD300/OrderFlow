import { useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/client'
import { orderApi } from '../api/endpoints'
import type { CardInput } from '../api/types'
import { Button, Card, ErrorMessage, Field, Input, PageTitle, Spinner } from '../components/ui'
import { newCheckoutKey, shouldReuseKey } from '../lib/checkoutKey'
import { fieldError } from '../lib/errors'
import { formatMoney } from '../lib/format'
import { CART_KEY, useCart } from '../lib/useCart'

const EMPTY_CARD = { cardNumber: '', expMonth: '', expYear: '', cvc: '' }

export function CheckoutPage() {
  const { cart } = useCart()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [card, setCard] = useState(EMPTY_CARD)
  // Generated once per attempt and resent on retries; see checkoutKey.ts
  const idempotencyKey = useRef(newCheckoutKey())

  const checkout = useMutation({
    mutationFn: (input: CardInput) => orderApi.checkout(input, idempotencyKey.current),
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

  if (cart.isPending) return <Spinner />
  if (cart.error) return <ErrorMessage error={cart.error} />
  if (cart.data.items.length === 0 && !checkout.isPending && !checkout.isSuccess) return <Navigate to="/cart" replace />

  const set = (key: keyof typeof EMPTY_CARD) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setCard((c) => ({ ...c, [key]: e.target.value }))

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    checkout.mutate({
      cardNumber: card.cardNumber.trim(),
      expMonth: Number(card.expMonth),
      expYear: Number(card.expYear),
      cvc: card.cvc.trim(),
    })
  }

  const error = checkout.error
  const status = error instanceof ApiError ? error.status : undefined

  return (
    <>
      <PageTitle>Checkout</PageTitle>
      <div className="grid gap-6 lg:grid-cols-[1fr_320px]">
        <Card>
          <form onSubmit={handleSubmit} className="space-y-4" aria-label="Payment details">
            {error && status !== 400 && (
              <div className="space-y-2">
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
            {status === 400 && <ErrorMessage error={error} />}
            <Field label="Card number" error={fieldError(error, 'cardNumber')}>
              <Input
                inputMode="numeric"
                autoComplete="cc-number"
                placeholder="4242 4242 4242 4242"
                value={card.cardNumber}
                onChange={set('cardNumber')}
                required
              />
            </Field>
            <div className="grid grid-cols-3 gap-3">
              <Field label="Month" error={fieldError(error, 'expMonth')}>
                <Input type="number" min={1} max={12} placeholder="MM" autoComplete="cc-exp-month" value={card.expMonth} onChange={set('expMonth')} required />
              </Field>
              <Field label="Year" error={fieldError(error, 'expYear')}>
                <Input type="number" min={2000} max={2100} placeholder="YYYY" autoComplete="cc-exp-year" value={card.expYear} onChange={set('expYear')} required />
              </Field>
              <Field label="CVC" error={fieldError(error, 'cvc')}>
                <Input inputMode="numeric" autoComplete="cc-csc" placeholder="123" value={card.cvc} onChange={set('cvc')} required />
              </Field>
            </div>
            <Button type="submit" className="w-full" disabled={checkout.isPending}>
              {checkout.isPending ? 'Placing order…' : `Pay ${formatMoney(cart.data.total)}`}
            </Button>
            <p className="text-xs text-stone-500">
              Demo payments only. Use 4242 4242 4242 4242 to succeed or 4000 0000 0000 0002 to see a decline, with any
              future date.
            </p>
          </form>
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
