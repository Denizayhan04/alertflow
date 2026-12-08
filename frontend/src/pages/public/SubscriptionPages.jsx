import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox, FieldError } from '../../components/ui'
import { t } from '../../i18n'

const PUBLIC = { skipUnauthorizedRedirect: true }
const generalError = (error) => (error && Object.keys(error.fields ?? {}).length === 0 ? error : null)

function BackLink() {
  return <Link to="/durum">{t('statusPage.back')}</Link>
}

/** Abonelik formu (UC-8, FR-4.10.1). Adres kayıtlı olsun olmasın aynı mesaj (FR-4.10.4). */
export function SubscribePage() {
  const notice = useQuery({
    queryKey: ['subscription-notice'],
    queryFn: () => api('/public/subscriptions/notice', PUBLIC),
    retry: false,
  })
  const [email, setEmail] = useState('')
  const [allServices, setAllServices] = useState(true)
  const [serviceIds, setServiceIds] = useState([])
  const [kvkkAccepted, setKvkkAccepted] = useState(false)
  const subscribe = useMutation({
    mutationFn: () =>
      api('/public/subscriptions', {
        method: 'POST',
        body: { email, allServices, serviceIds: allServices ? [] : serviceIds, kvkkAccepted },
        ...PUBLIC,
      }),
  })
  const toggle = (id) =>
    setServiceIds(serviceIds.includes(id) ? serviceIds.filter((x) => x !== id) : [...serviceIds, id])

  if (subscribe.isSuccess) {
    return (
      <>
        <h1>{t('statusPage.subscribe')}</h1>
        <p className="alert" role="status">
          {t('subscription.sent')}
        </p>
        <BackLink />
      </>
    )
  }
  return (
    <>
      <h1>{t('statusPage.subscribe')}</h1>
      <ErrorBox error={notice.error} />
      {notice.data && (
        <form
          className="stack"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            subscribe.mutate()
          }}
        >
          <ErrorBox error={generalError(subscribe.error)} />
          <div className="field">
            <label htmlFor="sub-email">{t('subscription.email')}</label>
            <input
              id="sub-email"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              aria-invalid={Boolean(subscribe.error?.fields?.email)}
            />
            <FieldError error={subscribe.error} name="email" />
          </div>
          <fieldset className="field">
            <legend>{t('subscription.services')}</legend>
            <label className="checks">
              <input type="radio" name="scope" checked={allServices} onChange={() => setAllServices(true)} />
              {t('subscription.allServices')}
            </label>
            <label className="checks">
              <input type="radio" name="scope" checked={!allServices} onChange={() => setAllServices(false)} />
              {t('subscription.someServices')}
            </label>
            {!allServices && (
              <div className="checks">
                {notice.data.services.map((s) => (
                  <label key={s.id}>
                    <input type="checkbox" checked={serviceIds.includes(s.id)} onChange={() => toggle(s.id)} />
                    {s.name}
                  </label>
                ))}
              </div>
            )}
            <FieldError error={subscribe.error} name="serviceIds" />
          </fieldset>
          <div className="kvkk-text code" tabIndex={0}>
            {notice.data.kvkkText}
          </div>
          <label className="checks">
            <input type="checkbox" checked={kvkkAccepted} onChange={(e) => setKvkkAccepted(e.target.checked)} />
            {t('subscription.kvkk')}
          </label>
          <FieldError error={subscribe.error} name="kvkkAccepted" />
          <button type="submit" className="button button-primary" disabled={subscribe.isPending}>
            {t('statusPage.subscribe')}
          </button>
          <BackLink />
        </form>
      )}
    </>
  )
}

/** E-postadaki onay bağlantısı; GET durum değiştirmez, onay düğmeyle POST edilir (PRD 16). */
export function SubscribeConfirmPage() {
  const [params] = useSearchParams()
  const token = params.get('t') ?? ''
  const confirm = useMutation({
    mutationFn: () => api('/public/subscriptions/confirm', { method: 'POST', body: { token }, ...PUBLIC }),
  })

  return (
    <>
      <h1>{t('subscription.confirmTitle')}</h1>
      {confirm.isSuccess ? (
        <p className="alert" role="status">
          {t('subscription.confirmed')}
        </p>
      ) : (
        <>
          <ErrorBox error={confirm.error} />
          <button
            type="button"
            className="button button-primary"
            disabled={confirm.isPending || token === ''}
            onClick={() => confirm.mutate()}
          >
            {t('subscription.confirm')}
          </button>
        </>
      )}
      <BackLink />
    </>
  )
}

/** Abonelikten çıkma (4.10-A4): bilgi gösterilir, düğme kaydı siler (FR-4.10.6). */
export function UnsubscribePage() {
  const [params] = useSearchParams()
  const token = params.get('t') ?? ''
  const info = useQuery({
    queryKey: ['unsubscribe', token],
    queryFn: () => api(`/public/subscriptions/unsubscribe/${encodeURIComponent(token)}`, PUBLIC),
    enabled: token !== '',
    retry: false,
  })
  const unsubscribe = useMutation({
    mutationFn: () =>
      api(`/public/subscriptions/unsubscribe/${encodeURIComponent(token)}`, { method: 'POST', ...PUBLIC }),
  })

  return (
    <>
      <h1>{t('subscription.unsubscribeTitle')}</h1>
      {unsubscribe.isSuccess ? (
        <p className="alert" role="status">
          {t('subscription.unsubscribed')}
        </p>
      ) : (
        <>
          <ErrorBox error={info.error ?? unsubscribe.error} />
          {info.data && (
            <>
              <p>{t('subscription.unsubscribeIntro', { email: info.data.email })}</p>
              <button
                type="button"
                className="button button-danger"
                disabled={unsubscribe.isPending}
                onClick={() => unsubscribe.mutate()}
              >
                {t('subscription.unsubscribe')}
              </button>
            </>
          )}
        </>
      )}
      <BackLink />
    </>
  )
}
