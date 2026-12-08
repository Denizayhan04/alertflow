import { describe, expect, it } from 'vitest'
import { t } from '.'

describe('t() (OR-10)', () => {
  it('anahtarı tr.json metnine çevirir', () => {
    expect(t('menu.incidents')).toBe('Olaylar')
  })

  it('yer tutucuları doldurur', () => {
    expect(t('error.serverWithId', { id: '7f3a9c' })).toContain('7f3a9c')
  })

  it('bilinmeyen anahtarı olduğu gibi döner', () => {
    expect(t('yok.boyle.bir.anahtar')).toBe('yok.boyle.bir.anahtar')
  })
})
