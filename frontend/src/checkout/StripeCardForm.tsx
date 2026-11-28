import { useState, type FormEvent, type ReactNode } from 'react'
import { CardElement, Elements, useElements, useStripe } from '@stripe/react-stripe-js'
import { loadStripe, type Stripe } from '@stripe/stripe-js'

// loadStripe injects Stripe's script once; cache the promise per key across renders
const stripePromises = new Map<string, Promise<Stripe | null>>()
function stripeFor(publishableKey: string) {
  if (!stripePromises.has(publishableKey)) stripePromises.set(publishableKey, loadStripe(publishableKey))
  return stripePromises.get(publishableKey)!
}

interface Props {
  publishableKey: string
  onPay: (payment: { paymentMethodId: string }) => void
  children: ReactNode
}

/**
 * Stripe Elements card field. The card number goes from Stripe's iframe straight to Stripe, which
 * returns a PaymentMethod id; only that id is sent to our server.
 */
export function StripeCardForm({ publishableKey, ...props }: Props) {
  return (
    <Elements stripe={stripeFor(publishableKey)}>
      <StripeCardFormInner {...props} />
    </Elements>
  )
}

function StripeCardFormInner({ onPay, children }: Omit<Props, 'publishableKey'>) {
  const stripe = useStripe()
  const elements = useElements()
  const [cardError, setCardError] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    const card = elements?.getElement(CardElement)
    if (!stripe || !card) return
    setCardError(null)
    const { paymentMethod, error } = await stripe.createPaymentMethod({ type: 'card', card })
    if (error || !paymentMethod) {
      setCardError(error?.message ?? 'Your card details could not be used.')
      return
    }
    onPay({ paymentMethodId: paymentMethod.id })
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-4" aria-label="Payment details">
      <div>
        <span className="mb-1 block text-sm font-medium text-stone-700">Card</span>
        <div className="rounded-md border border-stone-300 bg-white px-3 py-3 shadow-sm">
          <CardElement options={{ hidePostalCode: true }} />
        </div>
        {cardError && (
          <p role="alert" className="mt-1 text-sm text-red-600">
            {cardError}
          </p>
        )}
      </div>
      {children}
      <p className="text-xs text-stone-500">
        Payments are processed by Stripe in test mode. Try 4242 4242 4242 4242 with any future date and CVC.
      </p>
    </form>
  )
}
