import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, onUnauthorized } from './client'
import { mockFetch } from '../test/utils'

afterEach(() => onUnauthorized(null))

describe('API istemcisi (PRD 10.6)', () => {
  it('IF-12 durum değiştiren isteklerde XSRF-TOKEN çerezini X-XSRF-TOKEN başlığıyla gönderir', async () => {
    document.cookie = 'XSRF-TOKEN=abc123; path=/'
    const fetch = mockFetch({ 'POST /api/v1/auth/logout': [204] })
    await api('/auth/logout', { method: 'POST' })
    expect(fetch.mock.calls[0][1].headers['X-XSRF-TOKEN']).toBe('abc123')
  })

  it('GET isteğinde CSRF başlığı göndermez', async () => {
    document.cookie = 'XSRF-TOKEN=abc123; path=/'
    const fetch = mockFetch({ 'GET /api/v1/auth/me': [200, { id: 1 }] })
    await api('/auth/me')
    expect(fetch.mock.calls[0][1].headers['X-XSRF-TOKEN']).toBeUndefined()
  })

  it('IF-11 UI-4 hata gövdesini alan hatalarıyla birlikte ApiError olarak döner', async () => {
    mockFetch({
      'POST /api/v1/auth/login': [
        400,
        { kod: 'DOGRULAMA_HATASI', mesaj: 'Form alanlarında hata var.', alanlar: { email: 'Bu alan zorunludur.' }, hataKimligi: null },
      ],
    })
    const error = await api('/auth/login', { method: 'POST', body: {} }).catch((e) => e)
    expect(error).toBeInstanceOf(ApiError)
    expect(error.code).toBe('DOGRULAMA_HATASI')
    expect(error.fields).toEqual({ email: 'Bu alan zorunludur.' })
  })

  it('UI-5 sunucu hatasında genel Türkçe mesaj ve hata kimliği gösterilir, ham kod gösterilmez', async () => {
    mockFetch({ 'GET /api/v1/x': [500, { kod: 'SUNUCU_HATASI', mesaj: 'iç', alanlar: {}, hataKimligi: '7f3a9c' }] })
    const error = await api('/x').catch((e) => e)
    expect(error.message).toBe('İşlem tamamlanamadı, lütfen tekrar deneyin. (Hata kimliği: 7f3a9c)')
    expect(error.message).not.toContain('500')
  })

  it('UI-5 gövdesiz sunucu hatasında genel mesaj', async () => {
    mockFetch({ 'GET /api/v1/x': [502, undefined] })
    const error = await api('/x').catch((e) => e)
    expect(error.message).toBe('İşlem tamamlanamadı, lütfen tekrar deneyin.')
  })

  it("401'de kayıtlı yönlendirme işlevini çağırır", async () => {
    const handler = vi.fn()
    onUnauthorized(handler)
    mockFetch({ 'GET /api/v1/olaylar': [401, { kod: 'KIMLIK_DOGRULAMA_HATASI', mesaj: 'Oturum açmanız gerekiyor.' }] })
    await api('/olaylar').catch(() => {})
    expect(handler).toHaveBeenCalledOnce()
  })

  it('ağ hatasında anlaşılır Türkçe mesaj', async () => {
    globalThis.fetch = vi.fn(() => Promise.reject(new TypeError('Failed to fetch')))
    const error = await api('/x').catch((e) => e)
    expect(error.message).toContain('Sunucuya ulaşılamadı')
  })
})
