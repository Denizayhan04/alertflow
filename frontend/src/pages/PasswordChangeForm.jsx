import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { api } from '../api/client'
import { ErrorBox, FieldError } from '../components/ui'
import { useToast } from '../components/toastContext'
import { t } from '../i18n'

/** Hesabım > Parola değiştir (PRD 7.16, FR-4.14.3). */
export function PasswordChangeForm() {
  const toast = useToast()
  const [currentPassword, setCurrent] = useState('')
  const [newPassword, setNew] = useState('')
  const change = useMutation({
    mutationFn: () => api('/me/password', { method: 'POST', body: { currentPassword, newPassword } }),
    onSuccess: () => {
      setCurrent('')
      setNew('')
      toast(t('account.passwordChanged'))
    },
  })
  const generalError = change.error && Object.keys(change.error.fields ?? {}).length === 0 ? change.error : null

  return (
    <form
      className="card stack"
      onSubmit={(e) => {
        e.preventDefault()
        change.mutate()
      }}
      noValidate
    >
      <h2>{t('account.passwordTitle')}</h2>
      <ErrorBox error={generalError} />
      <div className="field">
        <label htmlFor="currentPassword">{t('account.currentPassword')}</label>
        <input
          id="currentPassword"
          type="password"
          autoComplete="current-password"
          value={currentPassword}
          onChange={(e) => setCurrent(e.target.value)}
          aria-invalid={Boolean(change.error?.fields?.currentPassword)}
        />
        <FieldError error={change.error} name="currentPassword" />
      </div>
      <div className="field">
        <label htmlFor="newPassword">{t('account.newPassword')}</label>
        <input
          id="newPassword"
          type="password"
          autoComplete="new-password"
          value={newPassword}
          onChange={(e) => setNew(e.target.value)}
          aria-invalid={Boolean(change.error?.fields?.newPassword)}
        />
        <p className="muted">{t('activation.passwordHint')}</p>
        <FieldError error={change.error} name="newPassword" />
      </div>
      <div>
        <button type="submit" className="button button-primary" disabled={change.isPending}>
          {t('account.changePassword')}
        </button>
      </div>
    </form>
  )
}
