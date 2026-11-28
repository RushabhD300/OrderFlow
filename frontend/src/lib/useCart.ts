import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { cartApi } from '../api/endpoints'
import type { Cart } from '../api/types'
import { useAuth } from '../auth/AuthContext'

export const CART_KEY = ['cart'] as const

/** The customer's cart; every mutation returns the updated cart, which replaces the cached one. */
export function useCart() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const enabled = user?.role === 'CUSTOMER'

  const cart = useQuery({ queryKey: CART_KEY, queryFn: cartApi.get, enabled })
  const onSuccess = (updated: Cart) => queryClient.setQueryData(CART_KEY, updated)

  const add = useMutation({
    mutationFn: ({ productId, quantity }: { productId: number; quantity: number }) => cartApi.add(productId, quantity),
    onSuccess,
  })
  const update = useMutation({
    mutationFn: ({ itemId, quantity }: { itemId: number; quantity: number }) => cartApi.update(itemId, quantity),
    onSuccess,
  })
  const remove = useMutation({ mutationFn: (itemId: number) => cartApi.remove(itemId), onSuccess })

  const itemCount = cart.data?.items.reduce((sum, item) => sum + item.quantity, 0) ?? 0
  return { cart, add, update, remove, itemCount, enabled }
}
