import { useEffect, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import { useAuth } from '../auth/useAuth'
import { ConfirmDialog, ErrorBox } from '../components/ui'
import { useToast } from '../components/toastContext'
import { t } from '../i18n'
import { PasswordChangeForm } from './PasswordChangeForm'
import { formatTime } from '../utils/format'

/** Hesabım (PRD 7.1, 7.16): Telegram bağlama (FR-4.1.7-10) ve parola değiştirme. */
export function AccountPage() {
  const { user } = useAuth()
  const client = useQueryClient()
  const toast = useToast()
  const [code, setCode] = useState(null)
  const [confirming, setConfirming] = useState(false)
  const linkCode = useMutation({
    mutationFn: () => api('/me/telegram/link-code', { method: 'POST' }),
    onSuccess: setCode,
  })
  const unlink = useMutation({
    mutationFn: () => api('/me/telegram', { method: 'DELETE' }),
    onSuccess: () => {
      setConfirming(false)
      client.invalidateQueries({ queryKey: ['auth', 'me'] })
      toast(t('account.disconnected'))
    },
  })
  const linked = Boolean(user?.telegramLinked)

  // Kod gösterilirken bağlantıyı yokla: bot kodu alınca panel "Telegram bağlandı" gösterir (PRD 7.1 adım 3).
  useEffect(() => {
    if (!code || linked) return undefined
    const timer = setInterval(() => client.invalidateQueries({ queryKey: ['auth', 'me'] }), 3000)
    return () => clearInterval(timer)
  }, [code, linked, client])

  if (!user) return null
  return (
    <section>
      <div className="page-header">
        <h1>{t('account.title')}</h1>
      </div>
      <p>{t('account.profile', { name: `${user.firstName} ${user.lastName}`, email: user.email })}</p>

      <div className="card stack">
        <h2>{t('account.telegram')}</h2>
        {linked ? (
          <>
            <p className="alert badge-ok" role="status">
              {t('account.telegramLinked')}
            </p>
            <div className="actions">
              <button type="button" className="button" onClick={() => setConfirming(true)}>
                {t('account.disconnect')}
              </button>
            </div>
          </>
        ) : (
          <>
            <p className="alert alert-warning">{t('account.telegramNotLinked')}</p>
            {code && (
              <div className="stack">
                <p>
                  {code.botLink ? (
                    <>
                      {t('account.step1', { bot: '' })}
                      <a href={code.botLink} target="_blank" rel="noreferrer">
                        @{code.botUsername}
                      </a>
                    </>
                  ) : (
                    t('account.step1NoLink')
                  )}
                </p>
                <p>{t('account.step2')}</p>
                <p>{t('account.step3')}</p>
                <p className="link-code" aria-live="polite">
                  {code.code}
                </p>
                <p className="muted">{t('account.codeExpires', { time: formatTime(code.expiresAt) })}</p>
                <p className="muted" role="status">
                  {t('account.waiting')}
                </p>
              </div>
            )}
            <ErrorBox error={linkCode.error} />
            <div className="actions">
              <button
                type="button"
                className="button button-primary"
                disabled={linkCode.isPending}
                onClick={() => linkCode.mutate()}
              >
                {code ? t('account.newCode') : t('account.connect')}
              </button>
            </div>
          </>
        )}
      </div>
      <PasswordChangeForm />

      {confirming && (
        <ConfirmDialog
          title={t('account.disconnectTitle')}
          confirmLabel={t('account.disconnect')}
          danger
          busy={unlink.isPending}
          onConfirm={() => unlink.mutate()}
          onCancel={() => setConfirming(false)}
        >
          {t('account.disconnectBody')}
          <ErrorBox error={unlink.error} />
        </ConfirmDialog>
      )}
    </section>
  )
}
