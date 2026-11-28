import type { ReactElement } from 'react'
import { render } from '@testing-library/react'
import { QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import { AuthProvider } from '../auth/AuthContext'
import { createQueryClient } from '../lib/queryClient'

/** Renders a page inside the real providers at the given URL. */
export function renderAt(path: string, routes: ReactElement) {
  const queryClient = createQueryClient()
  queryClient.setDefaultOptions({ queries: { ...queryClient.getDefaultOptions().queries, retry: false } })
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <AuthProvider>
          <Routes>
            {routes}
            <Route path="*" element={<p>other page</p>} />
          </Routes>
        </AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

export const customer = { id: 2, username: 'alice', email: 'alice@example.com', role: 'CUSTOMER' as const }
export const admin = { id: 1, username: 'admin', email: 'admin@example.com', role: 'ADMIN' as const }
