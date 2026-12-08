import { describe, expect, it, vi } from 'vitest'
import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { RotationEditor } from './RotationEditor'
import { mockFetch, renderWithProviders } from '../../test/utils'

const ROTATION = {
  handoverDay: 1,
  handoverTime: '09:00:00',
  startDate: '2026-12-14',
  members: [
    { id: 2, name: 'Ali Kaya', active: true },
    { id: 3, name: 'Elif Su', active: true },
  ],
}
const ELIGIBLE = [
  { id: 2, name: 'Ali Kaya', active: true },
  { id: 3, name: 'Elif Su', active: true },
  { id: 4, name: 'Can Ak', active: true },
]

function setup(saveResponse) {
  const fetch = mockFetch({ 'PUT /api/v1/admin/teams/7/rotation': saveResponse })
  const onDone = vi.fn()
  renderWithProviders(<RotationEditor teamId={7} rotation={ROTATION} eligible={ELIGIBLE} onDone={onDone} />)
  return { fetch, onDone }
}

function sentBody(fetch) {
  const call = fetch.mock.calls.findLast(([url, init]) => url.endsWith('/rotation') && init?.method === 'PUT')
  return JSON.parse(call[1].body)
}

describe('Rotasyon düzenleyici (4.11-A1, 4.11-A4)', () => {
  it('UI-10 sıra yukarı/aşağı düğmeleriyle değişir, eklenen üye sona gelir ve bu sırayla kaydedilir', async () => {
    const { fetch, onDone } = setup([200, {}])
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Elif Su yukarı' }))
    await user.click(screen.getByRole('button', { name: '+ Can Ak' }))
    const order = within(screen.getByRole('list', { name: 'Nöbet sırası' }))
      .getAllByRole('listitem')
      .map((li) => li.textContent.trim())
    expect(order).toEqual(['Elif Su', 'Ali Kaya', 'Can Ak'])

    await user.click(screen.getByRole('button', { name: 'Kaydet' }))
    expect(sentBody(fetch)).toMatchObject({ memberUserIds: [3, 2, 4], handoverDay: 1, handoverTime: '09:00', confirmGaps: false })
    expect(onDone).toHaveBeenCalled()
  })

  it('FR-4.11.6 boşluk oluşursa aralığı gösterir, onaylanınca confirmGaps ile yeniden gönderir', async () => {
    let calls = 0
    const { fetch } = setup(() => {
      calls += 1
      return calls === 1
        ? [409, {
            kod: 'DURUM_CATISMASI',
            mesaj: 'Bu değişiklikten sonra nöbetçisiz aralıklar oluşuyor.',
            alanlar: {},
            detay: { gaps: [{ startsAt: '2027-01-12T09:00:00+03:00', endsAt: '2027-01-19T09:00:00+03:00' }] },
          }]
        : [200, {}]
    })
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Kaydet' }))
    expect(
      await screen.findByText('Bu değişiklikten sonra 12.01.2027 09:00 - 19.01.2027 09:00 aralığında nöbetçi yok'),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Yine de kaydet' }))
    expect(sentBody(fetch).confirmGaps).toBe(true)
  })
})
