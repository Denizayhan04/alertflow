import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, X } from 'lucide-react'
import { api } from '../../api/client'
import { ConfirmDialog, ErrorBox, FieldError } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { gapText } from './gaps'
import { ScheduleTable } from './ScheduleTable'
import { HelpLabel } from '../../components/HelpLabel'

/** Sonraki Pazartesi (yerel tarih, yyyy-MM-dd). */
function nextMonday() {
  const d = new Date()
  d.setDate(d.getDate() + ((8 - d.getDay()) % 7 || 7))
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/**
 * Rotasyon düzenleyici (4.11-A1): sıra yukarı/aşağı düğmeleriyle (UI-10), devir günü ve saati (varsayılan Pazartesi
 * 09:00, BR-12), başlangıç tarihi, kaydetmeden önce 4 haftalık önizleme; boşluk oluşursa onay (4.11-A4).
 */
export function RotationEditor({ teamId, rotation, eligible, onDone }) {
  const client = useQueryClient()
  const toast = useToast()
  const [members, setMembers] = useState(rotation ? rotation.members.filter((m) => m.active) : [])
  const [handoverDay, setHandoverDay] = useState(rotation?.handoverDay ?? 1)
  const [handoverTime, setHandoverTime] = useState(rotation?.handoverTime?.slice(0, 5) ?? '09:00')
  const [startDate, setStartDate] = useState(rotation?.startDate ?? nextMonday())
  const [preview, setPreview] = useState(null)
  const [gaps, setGaps] = useState(null)

  const body = (confirmGaps) => ({
    handoverDay: Number(handoverDay),
    handoverTime,
    startDate,
    memberUserIds: members.map((m) => m.id),
    confirmGaps,
  })

  const previewMutation = useMutation({
    mutationFn: () => api(`/admin/teams/${teamId}/rotation/preview`, { method: 'POST', body: body(false) }),
    onSuccess: setPreview,
  })

  const save = useMutation({
    mutationFn: (confirmGaps) => api(`/admin/teams/${teamId}/rotation`, { method: 'PUT', body: body(confirmGaps) }),
    onSuccess: () => {
      setGaps(null)
      client.invalidateQueries({ queryKey: ['schedule', teamId] })
      toast(t('oncall.rotationSaved'))
      onDone()
    },
    onError: (error) => {
      if (error.detail?.gaps) setGaps(error.detail.gaps)
    },
  })

  function move(index, delta) {
    setMembers((list) => {
      const next = [...list]
      const [item] = next.splice(index, 1)
      next.splice(index + delta, 0, item)
      return next
    })
  }

  const available = eligible.filter((p) => !members.some((m) => m.id === p.id))
  const error = save.error && !gaps ? save.error : previewMutation.error

  return (
    <div className="card stack">
      <div>
        <span>{t('oncall.order')}</span>
        {members.length === 0 && <p className="muted">{t('oncall.noMembers')}</p>}
        <ol aria-label={t('oncall.order')}>
          {members.map((m, i) => (
            <li key={m.id}>
              {m.name}{' '}
              <button
                type="button"
                className="button button-ghost"
                aria-label={t('oncall.moveUp', { name: m.name })}
                disabled={i === 0}
                onClick={() => move(i, -1)}
              >
                <ArrowUp size={14} aria-hidden="true" />
              </button>
              <button
                type="button"
                className="button button-ghost"
                aria-label={t('oncall.moveDown', { name: m.name })}
                disabled={i === members.length - 1}
                onClick={() => move(i, 1)}
              >
                <ArrowDown size={14} aria-hidden="true" />
              </button>
              <button
                type="button"
                className="button button-ghost"
                aria-label={t('oncall.removeMember', { name: m.name })}
                onClick={() => setMembers((list) => list.filter((x) => x.id !== m.id))}
              >
                <X size={14} aria-hidden="true" />
              </button>
            </li>
          ))}
        </ol>
        {available.length > 0 && (
          <div className="checks">
            {available.map((p) => (
              <button key={p.id} type="button" className="button" onClick={() => setMembers((list) => [...list, p])}>
                + {p.name}
              </button>
            ))}
          </div>
        )}
        <FieldError error={error} name="memberUserIds" />
      </div>
      <div className="form-grid">
        <div className="field">
          <HelpLabel htmlFor="handover-day" label={t('oncall.handoverDay')} help={t('help.handover')} />
          <select id="handover-day" aria-describedby="handover-day-help" value={handoverDay} onChange={(e) => setHandoverDay(e.target.value)}>
            {[1, 2, 3, 4, 5, 6, 7].map((d) => (
              <option key={d} value={d}>
                {t(`day.${d}`)}
              </option>
            ))}
          </select>
          <FieldError error={error} name="handoverDay" />
        </div>
        <div className="field">
          <label htmlFor="handover-time">{t('oncall.handoverTime')}</label>
          <input id="handover-time" type="time" value={handoverTime} onChange={(e) => setHandoverTime(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="start-date">{t('oncall.startDate')}</label>
          <input id="start-date" type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} />
          <FieldError error={error} name="startDate" />
        </div>
      </div>
      {error && Object.keys(error.fields).length === 0 && <ErrorBox error={error} />}
      <div className="actions">
        {rotation && (
          <button type="button" className="button" onClick={onDone}>
            {t('common.cancel')}
          </button>
        )}
        <button type="button" className="button" onClick={() => previewMutation.mutate()} disabled={previewMutation.isPending}>
          {t('oncall.preview')}
        </button>
        <button type="button" className="button button-primary" onClick={() => save.mutate(false)} disabled={save.isPending}>
          {t('common.save')}
        </button>
      </div>
      {preview && (
        <div>
          <h3>{t('oncall.previewTitle')}</h3>
          <ScheduleTable segments={preview} />
        </div>
      )}
      {gaps && (
        <ConfirmDialog
          title={t('oncall.gapTitle')}
          confirmLabel={t('oncall.gapConfirm')}
          busy={save.isPending}
          onConfirm={() => save.mutate(true)}
          onCancel={() => setGaps(null)}
        >
          {gaps.map((g) => (
            <p key={g.startsAt}>{gapText(g)}</p>
          ))}
        </ConfirmDialog>
      )}
    </div>
  )
}
