import { describe, expect, it } from 'vitest'
import { containsPersonalData } from './personalData'

describe('containsPersonalData (FR-4.5.5)', () => {
  it('e-posta adresi ve 10+ rakamı yakalar', () => {
    expect(containsPersonalData('Bize ali@example.com yazın')).toBe(true)
    expect(containsPersonalData('Sipariş 12345678901 etkilendi')).toBe(true)
  })

  it('kısa sayıları ve boş metni geçirir', () => {
    expect(containsPersonalData('Hata oranı %12, 3 bölgede 503 yanıtı')).toBe(false)
    expect(containsPersonalData('')).toBe(false)
  })
})
