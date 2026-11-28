import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { productApi } from '../api/endpoints'
import { PRODUCT_TYPES, type ProductType } from '../api/types'
import { EmptyState, ErrorMessage, Input, PageTitle, Pagination, Select, Spinner } from '../components/ui'
import { formatMoney, titleCase } from '../lib/format'

const PAGE_SIZE = 12

export function CatalogPage() {
  // Filters live in the URL so searches can be shared and survive a refresh
  const [params, setParams] = useSearchParams()
  const q = params.get('q') ?? ''
  const type = (params.get('type') ?? '') as ProductType | ''
  const page = Number(params.get('page') ?? 0)
  const [search, setSearch] = useState(q)

  const update = (changes: Record<string, string>) => {
    const next = new URLSearchParams(params)
    for (const [key, value] of Object.entries(changes)) {
      if (value) next.set(key, value)
      else next.delete(key)
    }
    setParams(next, { replace: true })
  }

  // Debounce typing so we don't query on every keystroke
  useEffect(() => {
    if (search === q) return
    const timer = setTimeout(() => update({ q: search.trim(), page: '' }), 300)
    return () => clearTimeout(timer)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search])

  const products = useQuery({
    queryKey: ['products', { q, type, page }],
    queryFn: () => productApi.list({ q, type, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
  })

  return (
    <>
      <PageTitle>Shop</PageTitle>
      <div className="mb-6 grid gap-3 sm:grid-cols-[1fr_200px]">
        <Input
          type="search"
          placeholder="Search by name, brand or description"
          aria-label="Search products"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <Select aria-label="Product type" value={type} onChange={(e) => update({ type: e.target.value, page: '' })}>
          <option value="">All types</option>
          {PRODUCT_TYPES.map((t) => (
            <option key={t} value={t}>
              {titleCase(t)}
            </option>
          ))}
        </Select>
      </div>

      <ErrorMessage error={products.error} />
      {products.isPending ? (
        <Spinner />
      ) : products.data && products.data.content.length === 0 ? (
        <EmptyState>No products match your search.</EmptyState>
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {products.data?.content.map((p) => (
            <li key={p.id}>
              <Link
                to={`/products/${p.id}`}
                className="flex h-full flex-col rounded-lg border border-stone-200 bg-white p-5 shadow-sm transition hover:border-indigo-300 hover:shadow"
              >
                <span className="text-xs font-medium uppercase tracking-wide text-stone-500">
                  {p.brandName} · {titleCase(p.type)}
                </span>
                <span className="mt-1 font-semibold">{p.name}</span>
                <span className="mt-2 line-clamp-2 flex-1 text-sm text-stone-600">{p.description}</span>
                <span className="mt-4 flex items-baseline justify-between">
                  <span className="text-lg font-semibold">{formatMoney(p.price)}</span>
                  <StockLabel quantity={p.quantity} />
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {products.data && (
        <Pagination page={page} totalPages={products.data.totalPages} onChange={(p) => update({ page: p ? String(p) : '' })} />
      )}
    </>
  )
}

export function StockLabel({ quantity }: { quantity: number }) {
  if (quantity === 0) return <span className="text-sm font-medium text-red-600">Out of stock</span>
  if (quantity <= 3) return <span className="text-sm font-medium text-amber-700">Only {quantity} left</span>
  return <span className="text-sm text-stone-500">In stock</span>
}
