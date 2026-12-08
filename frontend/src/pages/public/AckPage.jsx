import { Link, useSearchParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import { SeverityBadge, StatusBadge } from '../../components/badges'
import { ErrorBox } from '../../components/ui'
import { t } from '../../i18n'

/**
 * Üstlenme onay sayfası (UC-2, 4.4-A1, Şekil 6b). Sayfayı açmak (GET) olayı üstlenmez; e-posta önizlemesi yanlışlıkla
 * üstlenmesin diye kullanıcı düğmeye basar (POST). 360 px'de tek sütun (UI-14).
 */
export default function AckPage() {
  const [params] = useSearchParams()
  const token = params.get('t') ?? ''
  const info = useQuery({
    queryKey: ['ack', token],
    queryFn: () => api(`/public/ack/${encodeURIComponent(token)}`, { skipUnauthorizedRedirect: true }),
    enabled: token !== '',
    retry: false,
  })
  const ack = useMutation({
    mutationFn: () =>
      api(`/public/ack/${encodeURIComponent(token)}`, { method: 'POST', skipUnauthorizedRedirect: true }),
  })

  let content
  if (ack.isSuccess) {
    content = (
      <>
        <p className="alert badge-ok" role="status">
          {t('ack.done', { number: ack.data.displayNumber })}
        </p>
        <Link className="button button-primary button-large" to={`/olaylar/${ack.data.number}`}>
          {t('ack.openIncident')}
        </Link>
      </>
    )
  } else if (token === '' || info.isError || ack.isError) {
    content = (
      <>
        <ErrorBox error={ack.error ?? info.error ?? { message: t('ack.missing') }} />
        <Link className="button button-primary button-large" to="/giris">
          {t('ack.login')}
        </Link>
      </>
    )
  } else if (!info.data) {
    content = <p role="status">{t('common.loading')}</p>
  } else {
    const i = info.data
    content = (
      <div className="card stack">
        <h2>
          {i.displayNumber} · {i.serviceName}
        </h2>
        <p>{i.title}</p>
        <div className="badges">
          <SeverityBadge severity={i.severity} />
          <StatusBadge status={i.status} />
        </div>
        <button
          type="button"
          className="button button-primary button-large"
          disabled={ack.isPending}
          onClick={() => ack.mutate()}
        >
          {t('ack.submit')}
        </button>
        <p className="muted">{t('ack.info')}</p>
      </div>
    )
  }

  return (
    <main className="public-page">
      <p className="brand">AlertFlow</p>
      <h1>{t('ack.title')}</h1>
      {content}
    </main>
  )
}
