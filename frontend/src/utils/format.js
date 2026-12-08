// Tarih, saat ve sayı biçimleme tek yerde (OR-9, UI-11): dd.MM.yyyy HH:mm, Europe/Istanbul, 24 saat.

const TIME_ZONE = 'Europe/Istanbul'

const dateTimeParts = new Intl.DateTimeFormat('tr-TR', {
  timeZone: TIME_ZONE,
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

const timeOnly = new Intl.DateTimeFormat('tr-TR', {
  timeZone: TIME_ZONE,
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

const numberFormat = new Intl.NumberFormat('tr-TR')

function toDate(value) {
  if (value === null || value === undefined || value === '') return null
  const date = value instanceof Date ? value : new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}

/** "21.12.2026 03:14" */
export function formatDateTime(value) {
  const date = toDate(value)
  if (!date) return ''
  const p = Object.fromEntries(dateTimeParts.formatToParts(date).map((x) => [x.type, x.value]))
  return `${p.day}.${p.month}.${p.year} ${p.hour}:${p.minute}`
}

/** "03:14" */
export function formatTime(value) {
  const date = toDate(value)
  return date ? timeOnly.format(date) : ''
}

/** "1.234,5" */
export function formatNumber(value) {
  return value === null || value === undefined ? '' : numberFormat.format(value)
}
