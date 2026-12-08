import { t } from '../i18n'

// Tek API istemcisi (PRD 10.6): CSRF başlığı (IF-12), IF-11 hata gövdesi, 401'de girişe yönlendirme,
// 5xx'te UI-5 mesajı. Ham HTTP kodu veya yığın izi kullanıcıya gösterilmez.

const BASE = '/api/v1'
const MUTATING = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

/** Sunucudan dönen hata. `fields` alan adı → Türkçe mesaj (UI-4). */
export class ApiError extends Error {
  constructor({ status, code, message, fields = {}, errorId = null, detail = null }) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fields = fields
    this.errorId = errorId
    this.detail = detail
  }
}

let unauthorizedHandler = null

/** Oturum düştüğünde (401) çağrılacak işlevi kaydeder; genellikle girişe yönlendirir. */
export function onUnauthorized(handler) {
  unauthorizedHandler = handler
}

export function readCookie(name) {
  const match = document.cookie.split('; ').find((row) => row.startsWith(`${name}=`))
  return match ? decodeURIComponent(match.slice(name.length + 1)) : null
}

/**
 * @param {string} path  `/api/v1` sonrası yol, ör. `/auth/me`
 * @param {{method?: string, body?: unknown, skipUnauthorizedRedirect?: boolean}} options
 */
export async function api(path, { method = 'GET', body, skipUnauthorizedRedirect = false } = {}) {
  const headers = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (MUTATING.has(method)) {
    const token = readCookie('XSRF-TOKEN')
    if (token) headers['X-XSRF-TOKEN'] = token
  }

  let response
  try {
    response = await fetch(`${BASE}${path}`, {
      method,
      headers,
      credentials: 'same-origin',
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError({ status: 0, code: 'AG_HATASI', message: t('error.network') })
  }

  if (response.status === 204) return null

  const payload = await response.json().catch(() => null)
  if (response.ok) return payload

  if (response.status === 401 && !skipUnauthorizedRedirect && unauthorizedHandler) {
    unauthorizedHandler()
  }

  if (response.status >= 500 || !payload || typeof payload.kod !== 'string') {
    const errorId = payload?.hataKimligi ?? null
    throw new ApiError({
      status: response.status,
      code: payload?.kod ?? 'SUNUCU_HATASI',
      message: errorId ? t('error.serverWithId', { id: errorId }) : t('error.server'),
      errorId,
    })
  }

  throw new ApiError({
    status: response.status,
    code: payload.kod,
    message: payload.mesaj,
    fields: payload.alanlar ?? {},
    errorId: payload.hataKimligi ?? null,
    detail: payload.detay ?? null,
  })
}
