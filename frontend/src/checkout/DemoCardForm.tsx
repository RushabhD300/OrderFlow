import { useState, type FormEvent, type ReactNode } from 'react'
import type { CardInput } from '../api/types'
import { Field, Input } from '../components/ui'
import { fieldError } from '../lib/errors'

const EMPTY = { cardNumber: '', expMonth: '', expYear: '', cvc: '' }

/** Card fields for the demo's mock gateway. With Stripe enabled, StripeCardForm is used instead. */
export function DemoCardForm({
  error,
  onPay,
  children,
}: {
  error: unknown
  onPay: (card: CardInput) => void
  children: ReactNode
}) {
  const [card, setCard] = useState(EMPTY)
  const set = (key: keyof typeof EMPTY) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setCard((c) => ({ ...c, [key]: e.target.value }))

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    onPay({
      cardNumber: card.cardNumber.trim(),
      expMonth: Number(card.expMonth),
      expYear: Number(card.expYear),
      cvc: card.cvc.trim(),
    })
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-4" aria-label="Payment details">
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
      {children}
      <p className="text-xs text-stone-500">
        Demo payments only. Use 4242 4242 4242 4242 to succeed or 4000 0000 0000 0002 to see a decline, with any
        future date.
      </p>
    </form>
  )
}
