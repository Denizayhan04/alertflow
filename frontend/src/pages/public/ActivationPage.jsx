import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox, FieldError } from '../../components/ui'
import { t } from '../../i18n'

/** Hesap etkinleştirme (FR-4.14.2, FR-4.14.3, KVKK onayı): bağlantıdaki tek kullanımlık anahtarla parola belirlenir. */
export default function ActivationPage() {
  const [params] = useSearchParams()
  const token = params.get('t') ?? ''
  const info = useQuery({
    queryKey: ['activation', token],
    queryFn: () => api(`/public/activation/${encodeURIComponent(token)}`, { skipUnauthorizedRedirect: true }),
    enabled: token !== '',
    retry: false,
  })
  const [password, setPassword] = useState('')
  const [kvkkAccepted, setKvkkAccepted] = useState(false)
  const activate = useMutation({
    mutationFn: () =>
      api('/public/activation', { method: 'POST', body: { token, password, kvkkAccepted }, skipUnauthorizedRedirect: true }),
  })

  let content
  if (activate.isSuccess) {
    content = (
      <>
        <p className="alert" role="status">
          {t('activation.done')}
        </p>
        <Link className="button button-primary" to="/giris">
          {t('login.submit')}
        </Link>
      </>
    )
  } else if (token === '' || info.isError) {
    content = <ErrorBox error={info.error ?? { message: t('activation.invalid') }} />
  } else if (!info.data) {
    content = <p role="status">{t('common.loading')}</p>
  } else {
    const generalError = activate.error && Object.keys(activate.error.fields).length === 0 ? activate.error : null
    content = (
      <form
        className="stack"
        onSubmit={(e) => {
          e.preventDefault()
          activate.mutate()
        }}
        noValidate
      >
        <p>{t('activation.hello', { name: info.data.firstName, email: info.data.email })}</p>
        <ErrorBox error={generalError} />
        <div className="kvkk-text code" tabIndex={0}>
          {info.data.kvkkText}
        </div>
        <label className="checks">
          <input type="checkbox" checked={kvkkAccepted} onChange={(e) => setKvkkAccepted(e.target.checked)} />
          {t('activation.kvkk')}
        </label>
        <FieldError error={activate.error} name="kvkkAccepted" />
        <div className="field">
          <label htmlFor="password">{t('activation.password')}</label>
          <input
            id="password"
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            aria-invalid={Boolean(activate.error?.fields?.password)}
          />
          <p className="muted">{t('activation.passwordHint')}</p>
          <FieldError error={activate.error} name="password" />
        </div>
        <button type="submit" className="button button-primary" disabled={activate.isPending}>
          {t('activation.submit')}
        </button>
      </form>
    )
  }

  return (
    <main className="auth-page">
      <div className="card auth-card">
        <p className="brand">{t('app.name')}</p>
        <h1>{t('activation.title')}</h1>
        {content}
      </div>
    </main>
  )
}
