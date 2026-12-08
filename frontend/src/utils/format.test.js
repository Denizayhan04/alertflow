import { describe, expect, it } from 'vitest'
import { formatDateTime, formatNumber, formatTime } from './format'

describe('biçimleme (OR-9, UI-11)', () => {
  it('UI-11 tarih-saat dd.MM.yyyy HH:mm, Europe/Istanbul', () => {
    expect(formatDateTime('2026-12-21T00:14:07Z')).toBe('21.12.2026 03:14')
    expect(formatDateTime('2026-12-21T03:14:07+03:00')).toBe('21.12.2026 03:14')
  })

  it('UI-11 gece yarısı 24 saat biçiminde 00 olarak gösterilir', () => {
    expect(formatTime('2026-12-20T21:05:00Z')).toBe('00:05')
  })

  it('boş veya geçersiz değer boş metin döner', () => {
    expect(formatDateTime(null)).toBe('')
    expect(formatDateTime('geçersiz')).toBe('')
  })

  it('OR-9 sayılar Türkiye biçiminde', () => {
    expect(formatNumber(1234.5)).toBe('1.234,5')
  })
})
