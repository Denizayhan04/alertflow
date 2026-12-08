import tr from './tr.json'

/**
 * Arayüz metinleri anahtarlarla tr.json'dan gelir (OR-10). {ad} biçimindeki yer tutucular doldurulur.
 */
export function t(key, params) {
  const template = tr[key]
  if (template === undefined) {
    if (import.meta.env.DEV) console.warn(`Eksik çeviri anahtarı: ${key}`)
    return key
  }
  if (!params) return template
  return template.replace(/\{(\w+)\}/g, (match, name) => (name in params ? String(params[name]) : match))
}
