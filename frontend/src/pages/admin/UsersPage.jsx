import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ROLES } from '../../auth/roles'
import { useAuth } from '../../auth/useAuth'
import { ConfirmDialog, ErrorBox, FieldError } from '../../components/ui'
import { usePaged } from '../../components/usePaged'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'

const ALL_ROLES = [ROLES.SYSTEM_ADMIN, ROLES.ON_CALL_ENGINEER, ROLES.SUPERVISOR]
const EMPTY = { firstName: '', lastName: '', email: '', roles: [] }

/** Kullanıcılar (UC-14, PRD 7.14): ekleme, düzenleme, kapatma, etkinleştirme bağlantısını yeniden gönderme. */
export function UsersPage() {
  const { user: me } = useAuth()
  const client = useQueryClient()
  const toast = useToast()
  const users = useQuery({ queryKey: ['admin-users'], queryFn: () => api('/admin/users') })
  const [form, setForm] = useState(null) // { id?, ...EMPTY }
  const [closing, setClosing] = useState(null) // { user, impact }
  const { rows, pager } = usePaged(users.data ?? [])

  const save = useMutation({
    mutationFn: (f) =>
      api(f.id ? `/admin/users/${f.id}` : '/admin/users', {
        method: f.id ? 'PATCH' : 'POST',
        body: { firstName: f.firstName, lastName: f.lastName, email: f.email, roles: f.roles },
      }),
    onSuccess: (_, f) => {
      client.invalidateQueries({ queryKey: ['admin-users'] })
      setForm(null)
      toast(f.id ? t('users.saved') : t('users.created'))
    },
  })

  const deactivate = useMutation({
    mutationFn: (id) => api(`/admin/users/${id}/deactivate`, { method: 'POST' }),
    onSuccess: () => {
      client.invalidateQueries({ queryKey: ['admin-users'] })
      setClosing(null)
      toast(t('users.deactivated'))
    },
  })

  const resend = useMutation({
    mutationFn: (id) => api(`/admin/users/${id}/resend-activation`, { method: 'POST' }),
    onSuccess: () => toast(t('users.resent')),
  })

  async function askDeactivate(user) {
    deactivate.reset()
    const impact = await api(`/admin/users/${user.id}/deactivation-impact`)
    setClosing({ user, impact })
  }

  function toggleRole(role) {
    setForm((f) => ({ ...f, roles: f.roles.includes(role) ? f.roles.filter((r) => r !== role) : [...f.roles, role] }))
  }

  return (
    <section>
      <div className="page-header">
        <h1>{t('menu.users')}</h1>
        <button
          type="button"
          className="button button-primary"
          onClick={() => {
            save.reset()
            setForm({ ...EMPTY })
          }}
        >
          {t('users.add')}
        </button>
      </div>

      {form && (
        <form
          className="card stack"
          onSubmit={(e) => {
            e.preventDefault()
            save.mutate(form)
          }}
          noValidate
        >
          <h2>{form.id ? t('users.edit') : t('users.add')}</h2>
          <ErrorBox error={save.error && Object.keys(save.error.fields).length === 0 ? save.error : null} />
          <div className="form-grid">
            {['firstName', 'lastName', 'email'].map((name) => (
              <div className="field" key={name}>
                <label htmlFor={`user-${name}`}>{t(`users.${name}`)}</label>
                <input
                  id={`user-${name}`}
                  type={name === 'email' ? 'email' : 'text'}
                  value={form[name]}
                  onChange={(e) => setForm({ ...form, [name]: e.target.value })}
                  aria-invalid={Boolean(save.error?.fields?.[name])}
                />
                <FieldError error={save.error} name={name} />
              </div>
            ))}
          </div>
          <fieldset className="field">
            <legend>{t('users.roles')}</legend>
            <div className="checks">
              {ALL_ROLES.map((role) => (
                <label key={role}>
                  <input type="checkbox" checked={form.roles.includes(role)} onChange={() => toggleRole(role)} />
                  {t(`role.${role}`)}
                </label>
              ))}
            </div>
            <FieldError error={save.error} name="roles" />
          </fieldset>
          <div className="actions">
            <button type="button" className="button" onClick={() => setForm(null)}>
              {t('common.cancel')}
            </button>
            <button type="submit" className="button button-primary" disabled={save.isPending}>
              {t('common.save')}
            </button>
          </div>
        </form>
      )}

      {users.isError && <ErrorBox error={users.error} />}
      <table className="table">
        <thead>
          <tr>
            <th>{t('users.name')}</th>
            <th>{t('users.email')}</th>
            <th>{t('users.roles')}</th>
            <th>{t('users.status')}</th>
            <th>{t('users.telegram')}</th>
            <th aria-label={t('common.actions')} />
          </tr>
        </thead>
        <tbody>
          {rows.map((u) => (
            <tr key={u.id}>
              <td>
                {u.firstName} {u.lastName}
              </td>
              <td>{u.email}</td>
              <td>{u.roles.map((r) => t(`role.${r}`)).join(', ')}</td>
              <td>{t(`userStatus.${u.status}`)}</td>
              <td>{u.telegramLinked ? t('common.yes') : t('common.no')}</td>
              <td>
                <div className="actions">
                  <button
                    type="button"
                    className="button"
                    onClick={() => {
                      save.reset()
                      setForm({ id: u.id, firstName: u.firstName, lastName: u.lastName, email: u.email, roles: u.roles })
                    }}
                  >
                    {t('common.edit')}
                  </button>
                  {u.status === 'PENDING_ACTIVATION' && (
                    <button type="button" className="button" onClick={() => resend.mutate(u.id)}>
                      {t('users.resend')}
                    </button>
                  )}
                  {u.status !== 'DEACTIVATED' && u.id !== me.id && (
                    <button type="button" className="button button-danger" onClick={() => askDeactivate(u)}>
                      {t('users.deactivate')}
                    </button>
                  )}
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {pager}

      {closing && (
        <ConfirmDialog
          title={t('users.deactivateTitle', { name: `${closing.user.firstName} ${closing.user.lastName}` })}
          confirmLabel={t('users.deactivate')}
          danger
          busy={deactivate.isPending}
          onConfirm={() => deactivate.mutate(closing.user.id)}
          onCancel={() => setClosing(null)}
        >
          <p>{t('users.deactivateText')}</p>
          {closing.impact.length > 0 && (
            <ul>
              {closing.impact.map((line) => (
                <li key={line}>{line}</li>
              ))}
            </ul>
          )}
          <ErrorBox error={deactivate.error} />
        </ConfirmDialog>
      )}
    </section>
  )
}
