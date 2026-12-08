import { t } from '../../i18n'

/** Durum sayfası (UC-7) için yer tutucu; Faz 1'de doldurulacak. Panel kodundan bağımsız lazy chunk (PERF-3). */
export default function StatusPage() {
  return (
    <main className="public-page">
      <h1>{t('status.title')}</h1>
      <p className="muted">{t('common.comingSoon')}</p>
    </main>
  )
}
