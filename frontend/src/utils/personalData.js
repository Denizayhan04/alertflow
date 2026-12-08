/** FR-4.5.5: e-posta adresi veya 10 ve daha fazla ardışık rakam. Sunucudaki kuralla aynı. */
const PERSONAL_DATA = /[^\s@]+@[^\s@]+\.[^\s@]+|\d{10,}/

export function containsPersonalData(text) {
  return Boolean(text) && PERSONAL_DATA.test(text)
}
