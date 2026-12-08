import { describe, expect, it } from 'vitest'
import { screen, within } from '@testing-library/react'
import { Route, Routes } from 'react-router'
import { AuthProvider } from '../auth/AuthContext'
import { RequireRole } from '../auth/RequireRole'
import { PanelLayout } from './PanelLayout'
import { mockFetch, renderWithProviders, USERS } from '../test/utils'

async function renderAs(user) {
  mockFetch({ 'GET /api/v1/auth/me': [200, user] })
  renderWithProviders(
    <AuthProvider>
      <Routes>
        <Route
          element={
            <RequireRole roles={[]}>
              <PanelLayout />
            </RequireRole>
          }
        >
          <Route path="/olaylar" element={<p>pano</p>} />
        </Route>
      </Routes>
    </AuthProvider>,
    { route: '/olaylar' },
  )
  const nav = await screen.findByRole('navigation', { name: 'Ana menü' })
  return within(nav).getAllByRole('link').map((a) => a.textContent)
}

describe('Panel düzeni (PRD 10.2)', () => {
  it('UI-1 Sistem Yöneticisi tüm yönetim ekranlarını sırayla görür', async () => {
    expect(await renderAs(USERS.admin)).toEqual([
      'Olaylar',
      'Nöbet Takvimi',
      'Olay Geçmişi',
      'Servisler',
      'Ekipler',
      'Kullanıcılar',
      'Hesabım',
    ])
  })

  it('UI-1 Nöbetçi Mühendis yönetim ekranlarını ve olay geçmişini görmez', async () => {
    expect(await renderAs(USERS.engineer)).toEqual(['Olaylar', 'Nöbet Takvimi', 'Hesabım'])
  })

  it('UI-1 Üst Seviye Yetkili olay geçmişini görür, yönetim ekranlarını görmez', async () => {
    expect(await renderAs(USERS.supervisor)).toEqual(['Olaylar', 'Nöbet Takvimi', 'Olay Geçmişi', 'Hesabım'])
  })

  it('UI-2 üst çubukta ad, roller ve çıkış düğmesi görünür', async () => {
    await renderAs(USERS.engineer)
    expect(screen.getByText('Emre Kaya')).toBeInTheDocument()
    expect(screen.getByText('Nöbetçi Mühendis')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Çıkış' })).toBeInTheDocument()
  })

  it('FR-4.1.10 Telegram bağlı olmayan nöbetçi mühendis uyarı görür', async () => {
    await renderAs(USERS.engineer)
    expect(screen.getByText('Telegram bağlı değil. Bildirimleri yalnızca e-postayla alırsınız.')).toBeInTheDocument()
  })

  it('FR-4.1.10 yalnızca Sistem Yöneticisi olan kullanıcı Telegram uyarısı görmez', async () => {
    await renderAs(USERS.admin)
    expect(screen.queryByText(/Telegram bağlı değil/)).not.toBeInTheDocument()
  })
})
