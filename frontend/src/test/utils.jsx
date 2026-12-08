import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { vi } from 'vitest'

export function renderWithProviders(ui, { route = '/' } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

export function jsonResponse(status, body) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('boş')) : Promise.resolve(body)),
  }
}

/** fetch'i yol bazında yanıtlayan sahte. `routes` = { 'GET /api/v1/auth/me': [status, body] } */
export function mockFetch(routes) {
  const fn = vi.fn((url, init = {}) => {
    const key = `${init.method ?? 'GET'} ${url}`
    const entry = routes[key]
    if (!entry) return Promise.resolve(jsonResponse(404, { kod: 'BULUNAMADI', mesaj: 'yok' }))
    const [status, body] = typeof entry === 'function' ? entry(init) : entry
    return Promise.resolve(jsonResponse(status, body))
  })
  globalThis.fetch = fn
  return fn
}

export const USERS = {
  admin: { id: 1, firstName: 'Sistem', lastName: 'Yöneticisi', email: 'admin@example.com', roles: ['SYSTEM_ADMIN'], telegramLinked: false },
  engineer: { id: 2, firstName: 'Emre', lastName: 'Kaya', email: 'emre@example.com', roles: ['ON_CALL_ENGINEER'], telegramLinked: false },
  supervisor: { id: 3, firstName: 'Ayşe', lastName: 'Yılmaz', email: 'ayse@example.com', roles: ['SUPERVISOR'], telegramLinked: true },
}
