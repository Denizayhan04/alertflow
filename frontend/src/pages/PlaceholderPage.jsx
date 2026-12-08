import { t } from '../i18n'

/** Faz 0: henüz yazılmamış ekranlar için yer tutucu. */
export function PlaceholderPage({ titleKey }) {
  return (
    <section className="page" aria-labelledby="page-title">
      <h1 id="page-title">{t(titleKey)}</h1>
      <p className="muted">{t('common.comingSoon')}</p>
    </section>
  )
}
