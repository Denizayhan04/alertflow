import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { hasAnyRole, ROLES } from '../../auth/roles'
import { useAuth } from '../../auth/useAuth'
import { ConfirmDialog, ErrorBox, FieldError } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { formatDateTime } from '../../utils/format'
import { t } from '../../i18n'
import { RotationEditor } from './RotationEditor'
import { ScheduleTable } from './ScheduleTable'
import { HelpLabel } from '../../components/HelpLabel'

/** Nöbet Takvimi (UC-9, PRD 7.11): şu anki nöbetçi, 4 haftalık takvim; yönetici için takas ve rotasyon. */
export function OnCallPage() {
  const { user } = useAuth()
  const isAdmin = hasAnyRole(user, [ROLES.SYSTEM_ADMIN])
  const teams = useQuery({ queryKey: ['teams'], queryFn: () => api('/teams') })
  const [selected, setSelected] = useState(null)
  const teamId = selected ?? teams.data?.[0]?.id ?? null

  if (teams.isError) return <ErrorBox error={teams.error} />
  if (!teams.data) return <p role="status">{t('common.loading')}</p>

  return (
    <section className="stack">
      <div className="page-header">
        <h1>{t('menu.oncall')}</h1>
        {teams.data.length > 0 && (
          <div className="field">
            <label htmlFor="team-select">{t('oncall.team')}</label>
            <select id="team-select" value={teamId ?? ''} onChange={(e) => setSelected(Number(e.target.value))}>
              {teams.data.map((team) => (
                <option key={team.id} value={team.id}>
                  {team.name}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>
      {teams.data.length === 0 && <p className="muted">{t('oncall.noTeams')}</p>}
      {teamId && <TeamSchedule key={teamId} teamId={teamId} isAdmin={isAdmin} />}
    </section>
  )
}

function TeamSchedule({ teamId, isAdmin }) {
  const schedule = useQuery({ queryKey: ['schedule', teamId], queryFn: () => api(`/teams/${teamId}/schedule?weeks=4`) })
  const [editing, setEditing] = useState(false)

  if (schedule.isError) return <ErrorBox error={schedule.error} />
  if (!schedule.data) return <p role="status">{t('common.loading')}</p>
  const s = schedule.data

  return (
    <>
      <div className="card">
        <h2>{t('oncall.current')}</h2>
        <p>
          <strong>{s.current ? s.current.name : t('oncall.nobody')}</strong>
        </p>
      </div>

      {s.gaps.length > 0 && (
        <div className="alert alert-warning" role="status">
          {s.gaps.map((g) => (
            <p key={g.startsAt}>{t('oncall.gapNow', { from: formatDateTime(g.startsAt), to: formatDateTime(g.endsAt) })}</p>
          ))}
        </div>
      )}

      <div>
        <h2>{t('oncall.schedule')}</h2>
        <ScheduleTable segments={s.segments} />
      </div>

      <div>
        <h2>{t('oncall.swaps')}</h2>
        <SwapList teamId={teamId} swaps={s.swaps} isAdmin={isAdmin} />
        {isAdmin && <SwapForm teamId={teamId} eligible={s.eligible} />}
      </div>

      {isAdmin && (
        <div>
          <h2>{t('oncall.rotation')}</h2>
          {editing || !s.rotation ? (
            <RotationEditor teamId={teamId} rotation={s.rotation} eligible={s.eligible} onDone={() => setEditing(false)} />
          ) : (
            <div className="card stack">
              <p>
                {t('oncall.rotationSummary', {
                  day: t(`day.${s.rotation.handoverDay}`),
                  time: s.rotation.handoverTime.slice(0, 5),
                })}
              </p>
              <ol>
                {s.rotation.members.map((m) => (
                  <li key={m.id}>{m.name}</li>
                ))}
              </ol>
              <div className="actions">
                <button type="button" className="button" onClick={() => setEditing(true)}>
                  {t('common.edit')}
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </>
  )
}

function SwapList({ teamId, swaps, isAdmin }) {
  const client = useQueryClient()
  const toast = useToast()
  const [deleting, setDeleting] = useState(null)
  const remove = useMutation({
    mutationFn: (id) => api(`/admin/teams/${teamId}/swaps/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      client.invalidateQueries({ queryKey: ['schedule', teamId] })
      toast(t('oncall.swapDeleted'))
    },
    onSettled: () => setDeleting(null),
  })

  if (swaps.length === 0) return <p className="muted">{t('oncall.noSwaps')}</p>
  return (
    <>
      <ErrorBox error={remove.error} />
      <table className="table">
        <tbody>
          {swaps.map((sw) => (
            <tr key={sw.id}>
              <td>
                {formatDateTime(sw.startsAt)} - {formatDateTime(sw.endsAt)}
              </td>
              <td>{sw.replacementName}</td>
              <td>
                {isAdmin && !sw.started && (
                  <button type="button" className="button" onClick={() => setDeleting(sw)}>
                    {t('common.delete')}
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {deleting && (
        <ConfirmDialog
          title={t('oncall.swapDeleteTitle')}
          confirmLabel={t('common.delete')}
          danger
          busy={remove.isPending}
          onConfirm={() => remove.mutate(deleting.id)}
          onCancel={() => setDeleting(null)}
        >
          <p>
            {formatDateTime(deleting.startsAt)} - {formatDateTime(deleting.endsAt)} · {deleting.replacementName}
          </p>
        </ConfirmDialog>
      )}
    </>
  )
}

function SwapForm({ teamId, eligible }) {
  const client = useQueryClient()
  const toast = useToast()
  const [form, setForm] = useState({ startsAt: '', endsAt: '', replacementUserId: '' })
  const add = useMutation({
    mutationFn: () =>
      api(`/admin/teams/${teamId}/swaps`, {
        method: 'POST',
        body: {
          startsAt: form.startsAt || null,
          endsAt: form.endsAt || null,
          replacementUserId: form.replacementUserId ? Number(form.replacementUserId) : null,
        },
      }),
    onSuccess: () => {
      setForm({ startsAt: '', endsAt: '', replacementUserId: '' })
      client.invalidateQueries({ queryKey: ['schedule', teamId] })
      toast(t('oncall.swapCreated'))
    },
  })
  const set = (name) => (e) => setForm({ ...form, [name]: e.target.value })

  return (
    <form
      className="card form-grid"
      onSubmit={(e) => {
        e.preventDefault()
        add.mutate()
      }}
      noValidate
    >
      <div className="field">
        <HelpLabel htmlFor="swap-start" label={t('oncall.from')} help={t('help.swap')} />
        <input id="swap-start" aria-describedby="swap-start-help" type="datetime-local" value={form.startsAt} onChange={set('startsAt')} />
        <FieldError error={add.error} name="startsAt" />
      </div>
      <div className="field">
        <label htmlFor="swap-end">{t('oncall.to')}</label>
        <input id="swap-end" type="datetime-local" value={form.endsAt} onChange={set('endsAt')} />
        <FieldError error={add.error} name="endsAt" />
      </div>
      <div className="field">
        <label htmlFor="swap-user">{t('oncall.replacement')}</label>
        <select id="swap-user" value={form.replacementUserId} onChange={set('replacementUserId')}>
          <option value="">{t('common.select')}</option>
          {eligible.map((p) => (
            <option key={p.id} value={p.id}>
              {p.name}
            </option>
          ))}
        </select>
        <FieldError error={add.error} name="replacementUserId" />
      </div>
      <div className="actions">
        <button type="submit" className="button button-primary" disabled={add.isPending}>
          {t('oncall.addSwap')}
        </button>
      </div>
      {add.error && Object.keys(add.error.fields).length === 0 && <ErrorBox error={add.error} />}
    </form>
  )
}

