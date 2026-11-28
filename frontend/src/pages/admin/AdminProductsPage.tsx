import { useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { adminApi, productApi } from '../../api/endpoints'
import type { Product, ProductInput } from '../../api/types'
import { Button, Card, EmptyState, ErrorMessage, Input, PageTitle, Pagination, Spinner } from '../../components/ui'
import { formatMoney, titleCase } from '../../lib/format'
import { ProductForm } from './ProductForm'

type Editing = { mode: 'create' } | { mode: 'edit'; product: Product } | null

export function AdminProductsPage() {
  const queryClient = useQueryClient()
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<Editing>(null)

  const products = useQuery({
    queryKey: ['products', { q, page, admin: true }],
    queryFn: () => productApi.list({ q, page, size: 20 }),
    placeholderData: keepPreviousData,
  })

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['products'] })

  const save = useMutation({
    mutationFn: (input: ProductInput) =>
      editing?.mode === 'edit'
        ? adminApi.updateProduct(editing.product.id, input, editing.product.version)
        : adminApi.createProduct(input),
    onSuccess: () => {
      setEditing(null)
      refresh()
    },
    onError: (error) => {
      // Another admin saved first: reload so the next attempt starts from their version
      if (error instanceof ApiError && error.status === 409) refresh()
    },
  })

  const remove = useMutation({ mutationFn: adminApi.deleteProduct, onSuccess: refresh })

  const startEditing = (next: Editing) => {
    save.reset()
    setEditing(next)
  }

  return (
    <>
      <PageTitle action={<Button onClick={() => startEditing({ mode: 'create' })}>New product</Button>}>Products</PageTitle>

      {editing && (
        <Card className="mb-6">
          <h2 className="mb-4 font-semibold">{editing.mode === 'edit' ? `Edit ${editing.product.name}` : 'New product'}</h2>
          <ProductForm
            key={editing.mode === 'edit' ? `${editing.product.id}-${editing.product.version}` : 'new'}
            initial={editing.mode === 'edit' ? editing.product : undefined}
            saving={save.isPending}
            error={save.error}
            onSubmit={(input) => save.mutate(input)}
            onCancel={() => setEditing(null)}
          />
        </Card>
      )}

      <div className="mb-4 max-w-md">
        <Input
          type="search"
          placeholder="Search products"
          aria-label="Search products"
          value={q}
          onChange={(e) => {
            setQ(e.target.value)
            setPage(0)
          }}
        />
      </div>
      <ErrorMessage error={products.error ?? remove.error} />

      {products.isPending ? (
        <Spinner />
      ) : products.data?.content.length === 0 ? (
        <EmptyState>No products found.</EmptyState>
      ) : (
        <Card className="overflow-x-auto p-0">
          <table className="w-full text-sm">
            <thead className="border-b border-stone-200 text-left text-stone-500">
              <tr>
                <th className="px-4 py-3 font-medium">Name</th>
                <th className="px-4 py-3 font-medium">Type</th>
                <th className="px-4 py-3 text-right font-medium">Price</th>
                <th className="px-4 py-3 text-right font-medium">Stock</th>
                <th className="px-4 py-3" />
              </tr>
            </thead>
            <tbody className="divide-y divide-stone-100">
              {products.data?.content.map((p) => (
                <tr key={p.id}>
                  <td className="px-4 py-3">
                    <div className="font-medium">{p.name}</div>
                    <div className="text-stone-500">{p.brandName}</div>
                  </td>
                  <td className="px-4 py-3">{titleCase(p.type)}</td>
                  <td className="px-4 py-3 text-right tabular-nums">{formatMoney(p.price)}</td>
                  <td className={`px-4 py-3 text-right tabular-nums ${p.quantity === 0 ? 'text-red-600' : ''}`}>{p.quantity}</td>
                  <td className="px-4 py-3">
                    <div className="flex justify-end gap-2">
                      <Button variant="secondary" onClick={() => startEditing({ mode: 'edit', product: p })}>
                        Edit
                      </Button>
                      <Button
                        variant="danger"
                        disabled={remove.isPending}
                        onClick={() => {
                          if (confirm(`Remove ${p.name} from the catalog? Past orders keep it.`)) remove.mutate(p.id)
                        }}
                      >
                        Remove
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
      {products.data && <Pagination page={page} totalPages={products.data.totalPages} onChange={setPage} />}
    </>
  )
}
