import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { productApi } from '../api/endpoints'
import { useAuth } from '../auth/AuthContext'
import { Button, Card, ErrorMessage, Input, Spinner } from '../components/ui'
import { formatMoney, titleCase } from '../lib/format'
import { useCart } from '../lib/useCart'
import { StockLabel } from './CatalogPage'

export function ProductPage() {
  const id = Number(useParams().id)
  const { user } = useAuth()
  const navigate = useNavigate()
  const { add } = useCart()
  const [quantity, setQuantity] = useState(1)
  const product = useQuery({ queryKey: ['product', id], queryFn: () => productApi.get(id) })

  if (product.isPending) return <Spinner />
  if (product.error) return <ErrorMessage error={product.error} />
  const p = product.data

  const handleAdd = () => {
    if (!user) {
      navigate('/login', { state: { from: `/products/${id}` } })
      return
    }
    add.mutate({ productId: p.id, quantity })
  }

  return (
    <div className="mx-auto max-w-2xl">
      <Link to="/" className="text-sm text-stone-500 hover:text-stone-800">
        ← Back to shop
      </Link>
      <Card className="mt-4">
        <p className="text-xs font-medium uppercase tracking-wide text-stone-500">
          {p.brandName} · {titleCase(p.type)}
        </p>
        <h1 className="mt-1 text-2xl font-semibold tracking-tight">{p.name}</h1>
        <p className="mt-4 text-stone-700">{p.description}</p>
        <div className="mt-6 flex items-baseline justify-between">
          <span className="text-2xl font-semibold">{formatMoney(p.price)}</span>
          <StockLabel quantity={p.quantity} />
        </div>

        {user?.role !== 'ADMIN' && p.quantity > 0 && (
          <div className="mt-6 flex items-end gap-3">
            <label className="w-24">
              <span className="mb-1 block text-sm font-medium text-stone-700">Quantity</span>
              <Input
                type="number"
                min={1}
                max={p.quantity}
                value={quantity}
                onChange={(e) => setQuantity(Math.max(1, Math.min(p.quantity, Number(e.target.value) || 1)))}
              />
            </label>
            <Button onClick={handleAdd} disabled={add.isPending} className="flex-1">
              {add.isPending ? 'Adding…' : 'Add to cart'}
            </Button>
          </div>
        )}
        {add.isSuccess && (
          <p className="mt-4 text-sm text-emerald-700">
            Added to your cart.{' '}
            <Link to="/cart" className="font-medium underline">
              View cart
            </Link>
          </p>
        )}
        {add.error && (
          <div className="mt-4">
            <ErrorMessage error={add.error} />
          </div>
        )}
      </Card>
    </div>
  )
}
