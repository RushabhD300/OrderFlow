import { useState, type FormEvent } from 'react'
import { PRODUCT_TYPES, type Product, type ProductInput, type ProductType } from '../../api/types'
import { Button, ErrorMessage, Field, Input, Select } from '../../components/ui'
import { fieldError, hasFieldErrors } from '../../lib/errors'
import { titleCase } from '../../lib/format'

interface Props {
  initial?: Product
  saving: boolean
  error: unknown
  onSubmit: (input: ProductInput) => void
  onCancel: () => void
}

export function ProductForm({ initial, saving, error, onSubmit, onCancel }: Props) {
  const [form, setForm] = useState({
    name: initial?.name ?? '',
    description: initial?.description ?? '',
    brandName: initial?.brandName ?? '',
    type: initial?.type ?? ('ELECTRONICS' as ProductType),
    price: initial ? String(initial.price) : '',
    quantity: initial ? String(initial.quantity) : '',
  })

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((f) => ({ ...f, [key]: e.target.value }))

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    onSubmit({ ...form, price: Number(form.price), quantity: Number(form.quantity) })
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-4" aria-label={initial ? `Edit ${initial.name}` : 'New product'}>
      {!hasFieldErrors(error) && <ErrorMessage error={error} />}
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Name" error={fieldError(error, 'name')}>
          <Input value={form.name} onChange={set('name')} maxLength={255} required />
        </Field>
        <Field label="Brand" error={fieldError(error, 'brandName')}>
          <Input value={form.brandName} onChange={set('brandName')} maxLength={255} required />
        </Field>
      </div>
      <Field label="Description" error={fieldError(error, 'description')}>
        <Input value={form.description} onChange={set('description')} maxLength={255} required />
      </Field>
      <div className="grid gap-4 sm:grid-cols-3">
        <Field label="Type" error={fieldError(error, 'type')}>
          <Select value={form.type} onChange={set('type')}>
            {PRODUCT_TYPES.map((t) => (
              <option key={t} value={t}>
                {titleCase(t)}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Price (USD)" error={fieldError(error, 'price')}>
          <Input type="number" min="0.01" step="0.01" value={form.price} onChange={set('price')} required />
        </Field>
        <Field label="Stock" error={fieldError(error, 'quantity')}>
          <Input type="number" min="0" step="1" value={form.quantity} onChange={set('quantity')} required />
        </Field>
      </div>
      <div className="flex justify-end gap-2">
        <Button type="button" variant="secondary" onClick={onCancel}>
          Cancel
        </Button>
        <Button type="submit" disabled={saving}>
          {saving ? 'Saving…' : initial ? 'Save changes' : 'Create product'}
        </Button>
      </div>
    </form>
  )
}
