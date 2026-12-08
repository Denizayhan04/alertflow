import { describe, expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import axe from 'axe-core'
import { mockFetch, renderWithProviders } from '../../test/utils'
import StatusPage from './StatusPage'
import AckPage from './AckPage'
import { SubscribePage } from './SubscriptionPages'

/**
 * QA-3: herkese açık sayfalarda axe'ta kritik ve ciddi ihlal olmamalı. jsdom renk ve yerleşim hesaplamadığı için
 * kontrast gibi görsel kurallar burada değil, Lighthouse ölçümünde denetlenir.
 */
async function seriousViolations(container) {
  const results = await axe.run(container, {
    rules: { 'color-contrast': { enabled: false }, region: { enabled: false } },
  })
  return results.violations
    .filter((v) => v.impact === 'critical' || v.impact === 'serious')
    .map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)
}

describe('erişilebilirlik (QA-3)', () => {
  it('durum sayfası', async () => {
    mockFetch({
      'GET /api/v1/public/status': [
        200,
        {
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
        },
      ],
    })
    const { container } = renderWithProviders(<StatusPage />, { route: '/' })
    await screen.findByText('1 serviste kesinti var')
    expect(await seriousViolations(container)).toEqual([])
  })

  it('üstlenme sayfası', async () => {
    mockFetch({
      'GET /api/v1/public/ack/abc': [
        200,
        {
          displayNumber: 'OLY-1',
          serviceName: 'Sipariş API',
          title: 'Yanıt süresi yüksek',
          severity: 'CRITICAL',
          status: 'TRIGGERED',
        },
      ],
    })
    const { container } = renderWithProviders(<AckPage />, { route: '/ustlen?t=abc' })
    await screen.findByText('Yanıt süresi yüksek')
    expect(await seriousViolations(container)).toEqual([])
  })

  it('abonelik formu', async () => {
    mockFetch({
      'GET /api/v1/public/subscriptions/notice': [
        200,
        { kvkkText: 'Aydınlatma metni.', services: [{ id: 1, name: 'Sipariş API' }] },
      ],
    })
    const { container } = renderWithProviders(<SubscribePage />, { route: '/durum/abone' })
    await screen.findByText('Aydınlatma metni.')
    expect(await seriousViolations(container)).toEqual([])
  })
})
