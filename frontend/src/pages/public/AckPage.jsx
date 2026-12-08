import { t } from '../../i18n'

/** Üstlenme onay sayfası (UC-2, 4.4-A1) için yer tutucu; Faz 1'de doldurulacak. */
export default function AckPage() {
  return (
    <main className="public-page">
      <h1>{t('ack.title')}</h1>
      <p className="muted">{t('common.comingSoon')}</p>
    </main>
  )
}
