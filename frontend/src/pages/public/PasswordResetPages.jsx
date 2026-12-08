import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox, FieldError } from '../../components/ui'
import { t } from '../../i18n'

function AuthCard({ title, children }) {
  return (
    <main className="auth-page">
      <div className="card auth-card">
        <p className="brand">{t('app.name')}</p>
        <h1>{title}</h1>
        {children}
      </div>
    </main>
  )
}

const generalError = (error) => (error && Object.keys(error.fields ?? {}).length === 0 ? error : null)

/** "Parolamı unuttum" (FR-4.1.4). Adres kayıtlı olsun olmasın aynı mesaj gösterilir (FR-4.1.5). */
export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const request = useMutation({
    mutationFn: () =>
      api('/public/password-reset/request', { method: 'POST', body: { email }, skipUnauthorizedRedirect: true }),
  })

  return (
    <AuthCard title={t('passwordReset.title')}>
      {request.isSuccess ? (
        <>
          <p className="alert" role="status">
            {t('passwordReset.sent')}
          </p>
          <Link to="/giris">{t('passwordReset.backToLogin')}</Link>
        </>
      ) : (
        <form
          className="stack"
          onSubmit={(e) => {
            e.preventDefault()
            request.mutate()
          }}
          noValidate
        >
          <p>{t('passwordReset.intro')}</p>
          <ErrorBox error={request.error} />
          <div className="field">
            <label htmlFor="email">{t('login.email')}</label>
            <input id="email" type="email" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} />
          </div>
          <button type="submit" className="button button-primary" disabled={request.isPending || email.trim() === ''}>
            {t('passwordReset.send')}
          </button>
          <Link to="/giris">{t('passwordReset.backToLogin')}</Link>
        </form>
      )}
    </AuthCard>
  )
}

/** Bağlantıdaki tek kullanımlık anahtarla yeni parola (FR-4.1.4, FR-4.14.3). */
export function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('t') ?? ''
  const [password, setPassword] = useState('')
  const confirm = useMutation({
    mutationFn: () =>
      api('/public/password-reset/confirm', { method: 'POST', body: { token, password }, skipUnauthorizedRedirect: true }),
  })

  return (
    <AuthCard title={t('passwordReset.newTitle')}>
      {confirm.isSuccess ? (
        <>
          <p className="alert" role="status">
            {t('passwordReset.done')}
          </p>
          <Link className="button button-primary" to="/giris">
            {t('login.submit')}
          </Link>
        </>
      ) : (
        <form
          className="stack"
          onSubmit={(e) => {
            e.preventDefault()
            confirm.mutate()
          }}
          noValidate
        >
          <ErrorBox error={generalError(confirm.error)} />
          <div className="field">
            <label htmlFor="password">{t('activation.password')}</label>
            <input
              id="password"
              type="password"
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              aria-invalid={Boolean(confirm.error?.fields?.password)}
            />
            <p className="muted">{t('activation.passwordHint')}</p>
            <FieldError error={confirm.error} name="password" />
          </div>
          <button type="submit" className="button button-primary" disabled={confirm.isPending || token === ''}>
            {t('passwordReset.save')}
          </button>
        </form>
      )}
    </AuthCard>
  )
}
