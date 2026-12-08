import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ConfirmDialog, ErrorBox, FieldError } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { gapText } from '../oncall/gaps'
import { t } from '../../i18n'

/** Ekip detayı (PRD 7.15): ad, üyeler, servisler, silme. */
export function TeamDetailPage() {
  const { id } = useParams()
  const team = useQuery({ queryKey: ['team', id], queryFn: () => api(`/admin/teams/${id}`) })
  if (team.isError) return <ErrorBox error={team.error} />
  if (!team.data) return <p role="status">{t('common.loading')}</p>
  return <TeamDetail key={JSON.stringify(team.data)} id={id} team={team.data} />
}

function TeamDetail({ id, team: data }) {
  const client = useQueryClient()
  const toast = useToast()
  const navigate = useNavigate()
  const team = { data }
  const users = useQuery({ queryKey: ['admin-users'], queryFn: () => api('/admin/users') })
  const [name, setName] = useState(data.name)
  const [members, setMembers] = useState(data.members.map((m) => m.id))
  const [gaps, setGaps] = useState(null)
  const [deleting, setDeleting] = useState(false)

  const refresh = (data) => {
    client.setQueryData(['team', id], data)
    client.invalidateQueries({ queryKey: ['teams'] })
  }

  const rename = useMutation({
    mutationFn: () => api(`/admin/teams/${id}`, { method: 'PATCH', body: { name } }),
    onSuccess: (data) => {
      refresh(data)
      toast(t('common.saved'))
    },
  })

  const saveMembers = useMutation({
    mutationFn: (confirmGaps) =>
      api(`/admin/teams/${id}/members`, { method: 'PUT', body: { userIds: members, confirmGaps } }),
    onSuccess: (data) => {
      setGaps(null)
      refresh(data)
      toast(t('teams.membersSaved'))
    },
    onError: (error) => {
      if (error.detail?.gaps) setGaps(error.detail.gaps)
    },
  })

  const remove = useMutation({
    mutationFn: () => api(`/admin/teams/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      client.invalidateQueries({ queryKey: ['teams'] })
      toast(t('teams.deleted'))
      navigate('/ekipler')
    },
    onSettled: () => setDeleting(false),
  })

  const current = new Set(team.data.members.map((m) => m.id))
  const candidates = (users.data ?? []).filter((u) => u.status === 'ACTIVE' || current.has(u.id))

  return (
    <section className="stack">
      <div className="page-header">
        <h1>{team.data.name}</h1>
        <button type="button" className="button button-danger" onClick={() => setDeleting(true)}>
          {t('teams.delete')}
        </button>
      </div>
      <ErrorBox error={remove.error} />

      <form
        className="card form-grid"
        onSubmit={(e) => {
          e.preventDefault()
          rename.mutate()
        }}
        noValidate
      >
        <div className="field">
          <label htmlFor="team-name">{t('teams.name')}</label>
          <input id="team-name" value={name} onChange={(e) => setName(e.target.value)} />
          <FieldError error={rename.error} name="name" />
        </div>
        <div className="actions">
          <button type="submit" className="button button-primary" disabled={rename.isPending}>
            {t('common.save')}
          </button>
        </div>
      </form>

      <div className="card">
        <h2>{t('teams.members')}</h2>
        <div className="checks">
          {candidates.map((u) => (
            <label key={u.id}>
              <input
                type="checkbox"
                checked={members.includes(u.id)}
                onChange={() =>
                  setMembers((m) => (m.includes(u.id) ? m.filter((x) => x !== u.id) : [...m, u.id]))
                }
              />
              {u.firstName} {u.lastName}
              <span className="muted">({u.roles.map((r) => t(`role.${r}`)).join(', ')})</span>
            </label>
          ))}
        </div>
        {saveMembers.error && !gaps && <ErrorBox error={saveMembers.error} />}
        <div className="actions">
          <button
            type="button"
            className="button button-primary"
            disabled={saveMembers.isPending}
            onClick={() => saveMembers.mutate(false)}
          >
            {t('teams.saveMembers')}
          </button>
        </div>
      </div>

      <div className="card">
        <h2>{t('teams.services')}</h2>
        {team.data.services.length === 0 ? (
          <p className="muted">{t('teams.noServices')}</p>
        ) : (
          <ul>
            {team.data.services.map((s) => (
              <li key={s.id}>
                <Link to={`/servisler/${s.id}`}>{s.name}</Link>
                {!s.active && <span className="badge">{t('services.inactive')}</span>}
              </li>
            ))}
          </ul>
        )}
      </div>

      {gaps && (
        <ConfirmDialog
          title={t('oncall.gapTitle')}
          confirmLabel={t('oncall.gapConfirm')}
          busy={saveMembers.isPending}
          onConfirm={() => saveMembers.mutate(true)}
          onCancel={() => setGaps(null)}
        >
          {gaps.map((g) => (
            <p key={g.startsAt}>{gapText(g)}</p>
          ))}
        </ConfirmDialog>
      )}
      {deleting && (
        <ConfirmDialog
          title={t('teams.deleteTitle', { name: team.data.name })}
          confirmLabel={t('teams.delete')}
          danger
          busy={remove.isPending}
          onConfirm={() => remove.mutate()}
          onCancel={() => setDeleting(false)}
        >
          <p>{t('teams.deleteText')}</p>
        </ConfirmDialog>
      )}
    </section>
  )
}
