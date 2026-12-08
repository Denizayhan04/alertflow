import { describe, expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router'
import { AuthProvider } from '../auth/AuthContext'
import { LoginPage } from './LoginPage'
import { mockFetch, renderWithProviders, USERS } from '../test/utils'

function setup(loginResponse) {
  const fetch = mockFetch({
    'GET /api/v1/auth/me': [401, { kod: 'KIMLIK_DOGRULAMA_HATASI', mesaj: 'x' }],
    'POST /api/v1/auth/login': loginResponse,
  })
  renderWithProviders(
    <AuthProvider>
      <Routes>
        <Route path="/giris" element={<LoginPage />} />
        <Route path="/olaylar" element={<p>olay panosu</p>} />
      </Routes>
    </AuthProvider>,
    { route: '/giris' },
  )
  return fetch
}

describe('Giriş sayfası (FR-4.1.1)', () => {
  it('başarılı girişte olay panosuna yönlenir', async () => {
    const fetch = setup([200, USERS.engineer])
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('E-posta'), 'emre@example.com')
    await user.type(screen.getByLabelText('Parola'), 'Parola12345')
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(await screen.findByText('olay panosu')).toBeInTheDocument()
    const body = JSON.parse(fetch.mock.calls.find(([, init]) => init?.method === 'POST')[1].body)
    expect(body).toEqual({ email: 'emre@example.com', password: 'Parola12345' })
  })

  it('4.1-A2 hatalı girişte genel mesaj gösterir', async () => {
    setup([401, { kod: 'KIMLIK_DOGRULAMA_HATASI', mesaj: 'E-posta veya parola hatalı.', alanlar: {}, hataKimligi: null }])
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('E-posta'), 'emre@example.com')
    await user.type(screen.getByLabelText('Parola'), 'yanlis')
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('E-posta veya parola hatalı.')
  })

  it('UI-4 alan hataları ilgili alanın altında gösterilir', async () => {
    setup([
      400,
      {
        kod: 'DOGRULAMA_HATASI',
        mesaj: 'Form alanlarında hata var.',
        alanlar: { email: 'Bu alan zorunludur.', password: 'Bu alan zorunludur.' },
        hataKimligi: null,
      },
    ])
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Giriş yap' }))

    const email = screen.getByLabelText('E-posta')
    expect(email).toHaveAttribute('aria-invalid', 'true')
    expect(email).toHaveAccessibleDescription('Bu alan zorunludur.')
  })

  it('FR-4.1.2 kilitli hesap mesajını gösterir', async () => {
    setup([401, { kod: 'HESAP_KILITLI', mesaj: 'Hesap geçici olarak kilitlendi. 15 dakika sonra tekrar deneyin.', alanlar: {} }])
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('E-posta'), 'emre@example.com')
    await user.type(screen.getByLabelText('Parola'), 'Parola12345')
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Hesap geçici olarak kilitlendi.')
  })
})
