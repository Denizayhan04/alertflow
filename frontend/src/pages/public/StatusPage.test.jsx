import { describe, expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import { mockFetch, renderWithProviders } from '../../test/utils'
import StatusPage from './StatusPage'

const STATUS = {
  overallStatus: 'PARTIAL_OUTAGE',
  overallText: '1 serviste kesinti var',
  services: [{ name: 'Sipariş API', status: 'PARTIAL_OUTAGE' }],
  ongoing: [
    {
      service: 'Sipariş API',
      stage: 'Neden Belirlendi',
      startedAt: '2026-12-21T03:14:00+03:00',
      updates: [{ at: '2026-12-21T03:25:00+03:00', stage: 'Neden Belirlendi', message: 'Düzeltme uygulanıyor.' }],
    },
  ],
  recent: [],
  generatedAt: '2026-12-21T03:31:00+03:00',
}

describe('StatusPage (FR-4.9.x)', () => {
  it('genel durumu, servisleri, süren olayı ve boş geçmiş mesajını gösterir', async () => {
    mockFetch({ 'GET /api/v1/public/status': [200, STATUS] })
    renderWithProviders(<StatusPage />, { route: '/' })
    expect(await screen.findByText('1 serviste kesinti var')).toBeInTheDocument()
    expect(screen.getAllByText('Kısmi Kesinti').length).toBeGreaterThan(0)
    expect(screen.getByText('Düzeltme uygulanıyor.')).toBeInTheDocument()
    expect(screen.getByText('Son 30 günde olay yaşanmadı.')).toBeInTheDocument()
    expect(screen.getByText(/Son güncelleme: 03:31/)).toBeInTheDocument()
  })

  it('istek başarısızsa uyarı gösterir (4.9-A2)', async () => {
    mockFetch({ 'GET /api/v1/public/status': [503, null] })
    renderWithProviders(<StatusPage />, { route: '/' })
    expect(await screen.findByText('Durum bilgisi şu an güncellenemiyor.')).toBeInTheDocument()
  })
})
