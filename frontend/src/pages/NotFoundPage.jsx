import { Link } from 'react-router'
import { t } from '../i18n'

export function NotFoundPage() {
  return (
    <section className="page" aria-labelledby="nf-title">
      <h1 id="nf-title">{t('common.notFound')}</h1>
      <Link to="/">{t('common.backHome')}</Link>
    </section>
  )
}
