import { describe, expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import { Route, Routes } from 'react-router'
import { AuthProvider } from './AuthContext'
import { RequireRole } from './RequireRole'
import { mockFetch, renderWithProviders, USERS } from '../test/utils'

function setup(user, roles) {
  mockFetch({
    'GET /api/v1/auth/me': user ? [200, user] : [401, { kod: 'KIMLIK_DOGRULAMA_HATASI', mesaj: 'x' }],
  })
  renderWithProviders(
    <AuthProvider>
      <Routes>
        <Route path="/giris" element={<p>giriş sayfası</p>} />
        <Route
          path="/korumali"
          element={
            <RequireRole roles={roles}>
              <p>gizli içerik</p>
            </RequireRole>
          }
        />
      </Routes>
    </AuthProvider>,
    { route: '/korumali' },
  )
}

describe('RequireRole (PRD 10.6, FR-4.1.6)', () => {
  it('oturum yoksa giriş sayfasına yönlendirir', async () => {
    setup(null, [])
    expect(await screen.findByText('giriş sayfası')).toBeInTheDocument()
  })

  it('izinli role içeriği gösterir', async () => {
    setup(USERS.admin, ['SYSTEM_ADMIN'])
    expect(await screen.findByText('gizli içerik')).toBeInTheDocument()
  })

  it('4.1-A3 yetkisiz role "Bu sayfayı görüntüleme yetkiniz yok" gösterir', async () => {
    setup(USERS.engineer, ['SYSTEM_ADMIN'])
    expect(await screen.findByRole('heading', { name: 'Bu sayfayı görüntüleme yetkiniz yok' })).toBeInTheDocument()
    expect(screen.queryByText('gizli içerik')).not.toBeInTheDocument()
  })

  it('çoklu rolde yetkiler birleşir (BR-1)', async () => {
    setup({ ...USERS.engineer, roles: ['ON_CALL_ENGINEER', 'SUPERVISOR'] }, ['SYSTEM_ADMIN', 'SUPERVISOR'])
    expect(await screen.findByText('gizli içerik')).toBeInTheDocument()
  })
})
