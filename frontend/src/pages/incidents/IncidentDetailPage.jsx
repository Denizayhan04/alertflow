import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ImpactBadge, SeverityBadge, StatusBadge, UnansweredBadge } from '../../components/badges'
import { ConfirmDialog, Dialog, ErrorBox, FieldError } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { formatDateTime, formatTime } from '../../utils/format'
import { containsPersonalData } from '../../utils/personalData'

const STAGES = ['INVESTIGATING', 'IDENTIFIED', 'MONITORING']
const IMPACTS = ['DEGRADED_PERFORMANCE', 'PARTIAL_OUTAGE', 'MAJOR_OUTAGE']

function duration(seconds) {
  if (seconds === null || seconds === undefined) return '—'
  return seconds < 60 ? t('incident.seconds', { seconds }) : t('incident.minutes', { minutes: Math.round(seconds / 60) })
}

/** Olay detayı (PRD 10.2, Şekil 5b): zaman çizelgesi, olay bilgileri, Üstlen / Durumu Güncelle / Kapat. */
export function IncidentDetailPage() {
  const { number } = useParams()
  const client = useQueryClient()
  const toast = useToast()
  const [dialog, setDialog] = useState(null)
  const key = ['incident', number]
  const incident = useQuery({ queryKey: key, queryFn: () => api(`/incidents/${number}`), refetchInterval: 15_000 })
  const refresh = (detail) => {
    client.setQueryData(key, detail)
    client.invalidateQueries({ queryKey: ['incidents'] })
  }
  const acknowledge = useMutation({
    mutationFn: () => api(`/incidents/${number}/acknowledge`, { method: 'POST' }),
    onSuccess: (detail) => {
      refresh(detail)
      toast(t('incidents.acknowledged', { number: detail.displayNumber }))
    },
    onError: () => client.invalidateQueries({ queryKey: key }),
  })

  if (incident.isError) return <ErrorBox error={incident.error} />
  const i = incident.data
  if (!i) return <p role="status">{t('common.loading')}</p>

  return (
    <section>
      <div className="page-header">
        <h1>
          {i.displayNumber} · {i.serviceName}: {i.title}
        </h1>
        <div className="actions">
          {i.permissions.acknowledge && (
            <button
              type="button"
              className="button button-primary"
              disabled={acknowledge.isPending}
              onClick={() => acknowledge.mutate()}
            >
              {t('incidents.acknowledge')}
            </button>
          )}
          {i.permissions.update && (
            <button type="button" className="button" onClick={() => setDialog('update')}>
              {t('incident.update')}
            </button>
          )}
          {i.status === 'TRIGGERED' ? (
            <span className="muted">
              <button type="button" className="button" disabled>
                {t('incident.close')}
              </button>{' '}
              {t('incident.closeDisabled')}
            </span>
          ) : (
            i.permissions.close && (
              <button type="button" className="button button-danger" onClick={() => setDialog('close')}>
                {t('incident.close')}
              </button>
            )
          )}
        </div>
      </div>
      <div className="badges">
        <SeverityBadge severity={i.severity} />
        <StatusBadge status={i.status} />
        <ImpactBadge impact={i.impact} />
        {i.unanswered && <UnansweredBadge />}
        <span className="badge">{t('incidents.alertCount', { count: i.alertCount })}</span>
      </div>
      <ErrorBox error={acknowledge.error} />
      {i.escalationStopped && i.status === 'TRIGGERED' && <p className="alert alert-warning">{t('incident.escalationStopped')}</p>}

      <div className="detail-grid">
        <div>
          <h2>{t('incident.timeline')}</h2>
          <ol className="timeline">
            {i.timeline.map((e, index) => (
              <li key={index}>
                <time dateTime={e.at} title={formatDateTime(e.at)}>
                  {formatTime(e.at)}
                </time>
                <div>
                  {e.description}
                  {e.publicMessage && <p className="public-message">{e.publicMessage}</p>}
                </div>
              </li>
            ))}
          </ol>
        </div>
        <aside>
          <h2>{t('incident.info')}</h2>
          <dl className="info-list">
            <dt>{t('incident.service')}</dt>
            <dd>{i.serviceName}</dd>
            <dt>{t('incident.team')}</dt>
            <dd>{i.teamName ?? '—'}</dd>
            <dt>{t('incident.level')}</dt>
            <dd>{i.currentLevel ? `${i.currentLevel} / ${i.levelCount ?? '—'}` : '—'}</dd>
            <dt>{t('incident.openedAt')}</dt>
            <dd>{formatDateTime(i.openedAt)}</dd>
            <dt>{t('incident.source')}</dt>
            <dd>{t(`source.${i.source}`)}</dd>
            <dt>{t('incident.owner')}</dt>
            <dd>{i.acknowledgedBy ?? '—'}</dd>
            <dt>{t('incident.ackDuration')}</dt>
            <dd>{duration(i.acknowledgeSeconds)}</dd>
            <dt>{t('incident.resolveDuration')}</dt>
            <dd>{duration(i.resolveSeconds)}</dd>
          </dl>
          <h2>{t('incident.publicMessage')}</h2>
          {i.lastPublicMessage ? (
            <div className="status-card">
              <p>{i.lastPublicMessage.message}</p>
              <p className="muted">{formatDateTime(i.lastPublicMessage.at)}</p>
            </div>
          ) : (
            <p className="muted">{t('incident.notPublished')}</p>
          )}
          {i.status === 'RESOLVED' && (
            <>
              <h2>{t('incident.resolutionNote')}</h2>
              <p>{i.resolutionNote}</p>
              <p>
                <Link to={`/olaylar/${i.number}/rapor`}>{t('incident.report')}</Link>
              </p>
            </>
          )}
        </aside>
      </div>

      {dialog === 'update' && (
        <UpdateDialog
          incident={i}
          onClose={() => setDialog(null)}
          onDone={(detail) => {
            refresh(detail)
            setDialog(null)
            toast(t('incident.updated'))
          }}
        />
      )}
      {dialog === 'close' && (
        <CloseDialog
          incident={i}
          onClose={() => setDialog(null)}
          onDone={(detail) => {
            refresh(detail)
            setDialog(null)
            toast(t('incident.closed', { number: detail.displayNumber }))
          }}
        />
      )}
    </section>
  )
}

/** Durumu Güncelle (UC-3, FR-4.5.x): form → Önizle → Yayımla; kişisel veri uyarısında "Yine de yayımla". */
function UpdateDialog({ incident, onClose, onDone }) {
  const [form, setForm] = useState({
    stage: STAGES.includes(incident.status) ? incident.status : 'INVESTIGATING',
    impact: '',
    internalNote: '',
    publicMessage: '',
  })
  const body = (confirmed) => ({
    stage: form.stage,
    impact: form.impact || null,
    internalNote: form.internalNote,
    publicMessage: form.publicMessage,
    personalDataConfirmed: confirmed,
  })
  const preview = useMutation({
    mutationFn: () => api(`/incidents/${incident.number}/updates/preview`, { method: 'POST', body: body(false) }),
  })
  const publish = useMutation({
    mutationFn: (confirmed) => api(`/incidents/${incident.number}/updates`, { method: 'POST', body: body(confirmed) }),
    onSuccess: onDone,
  })
  const set = (field) => (e) => setForm({ ...form, [field]: e.target.value })
  const error = preview.error ?? publish.error
  const generalError = error && Object.keys(error.fields).length === 0 ? error : null

  if (preview.data && !preview.isPending) {
    const warning = preview.data.personalDataWarning || containsPersonalData(form.publicMessage)
    return (
      <Dialog title={t('incident.previewTitle')} onClose={onClose}>
        <div className="dialog-body stack">
          <div className="status-card">
            <strong>{t(`incidentStatus.${form.stage}`)}</strong>
            {preview.data.publicMessage ? (
              <p>{preview.data.publicMessage}</p>
            ) : (
              <p className="muted">{t('incident.previewStageOnly')}</p>
            )}
          </div>
          {warning && <p className="alert alert-warning">{t('incident.personalDataWarning')}</p>}
          <ErrorBox error={publish.error} />
        </div>
        <div className="actions">
          <button type="button" className="button" onClick={() => preview.reset()} disabled={publish.isPending}>
            {t('incident.back')}
          </button>
          <button
            type="button"
            className="button button-primary"
            disabled={publish.isPending}
            onClick={() => publish.mutate(warning)}
          >
            {warning ? t('incident.publishAnyway') : t('incident.publish')}
          </button>
        </div>
      </Dialog>
    )
  }

  return (
    <Dialog title={t('incident.updateTitle')} onClose={onClose}>
      <form
        className="dialog-body"
        noValidate
        onSubmit={(e) => {
          e.preventDefault()
          preview.mutate()
        }}
      >
        <ErrorBox error={generalError} />
        <div className="field">
          <label htmlFor="stage">{t('incident.stage')}</label>
          <select id="stage" value={form.stage} onChange={set('stage')}>
            {STAGES.map((s) => (
              <option key={s} value={s}>
                {t(`incidentStatus.${s}`)}
              </option>
            ))}
          </select>
          <FieldError error={error} name="stage" />
        </div>
        <div className="field">
          <label htmlFor="impact">{t('incident.impact')}</label>
          <select id="impact" value={form.impact} onChange={set('impact')}>
            <option value="">
              {t('incident.keepImpact')}
              {incident.impact ? ` (${t(`impact.${incident.impact}`)})` : ''}
            </option>
            {IMPACTS.map((s) => (
              <option key={s} value={s}>
                {t(`impact.${s}`)}
              </option>
            ))}
          </select>
          <FieldError error={error} name="impact" />
        </div>
        <div className="field">
          <label htmlFor="internalNote">{t('incident.internalNote')}</label>
          <textarea id="internalNote" rows={3} maxLength={2000} value={form.internalNote} onChange={set('internalNote')} />
          <p className="muted">
            {t('incident.internalNoteHint')} {t('incident.counter', { count: form.internalNote.length, max: 2000 })}
          </p>
          <FieldError error={error} name="internalNote" />
        </div>
        <div className="field">
          <label htmlFor="publicMessage">{t('incident.publicMessageLabel')}</label>
          <textarea id="publicMessage" rows={3} maxLength={500} value={form.publicMessage} onChange={set('publicMessage')} />
          <p className="muted">
            {t('incident.publicMessageHint')} {t('incident.counter', { count: form.publicMessage.length, max: 500 })}
          </p>
          <FieldError error={error} name="publicMessage" />
        </div>
        <div className="actions">
          <button type="button" className="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button type="submit" className="button button-primary" disabled={preview.isPending}>
            {t('incident.preview')}
          </button>
        </div>
      </form>
    </Dialog>
  )
}

/** Olayı Kapat (UC-4, FR-4.6.x): çözüm notu, varsayılan kapanış mesajı, onay penceresi (UI-7). */
function CloseDialog({ incident, onClose, onDone }) {
  const [note, setNote] = useState('')
  const [message, setMessage] = useState(t('incident.defaultClosingMessage'))
  const [confirming, setConfirming] = useState(false)
  const close = useMutation({
    mutationFn: () =>
      api(`/incidents/${incident.number}/close`, {
        method: 'POST',
        body: { resolutionNote: note, closingMessage: message },
      }),
    onSuccess: onDone,
    onError: () => setConfirming(false),
  })
  const generalError = close.error && Object.keys(close.error.fields).length === 0 ? close.error : null

  if (confirming) {
    return (
      <ConfirmDialog
        title={t('incident.closeConfirmTitle')}
        confirmLabel={t('incident.close')}
        danger
        busy={close.isPending}
        onConfirm={() => close.mutate()}
        onCancel={() => setConfirming(false)}
      >
        {t('incident.closeConfirm', { number: incident.displayNumber })}
      </ConfirmDialog>
    )
  }

  return (
    <Dialog title={t('incident.closeTitle')} onClose={onClose}>
      <form
        className="dialog-body"
        noValidate
        onSubmit={(e) => {
          e.preventDefault()
          setConfirming(true)
        }}
      >
        <ErrorBox error={generalError} />
        <div className="field">
          <label htmlFor="resolutionNote">{t('incident.resolutionNote')}</label>
          <textarea id="resolutionNote" rows={3} maxLength={2000} value={note} onChange={(e) => setNote(e.target.value)} />
          <p className="muted">
            {t('incident.resolutionNoteHint')} {t('incident.counter', { count: note.length, max: 2000 })}
          </p>
          <FieldError error={close.error} name="resolutionNote" />
        </div>
        <div className="field">
          <label htmlFor="closingMessage">{t('incident.closingMessage')}</label>
          <textarea id="closingMessage" rows={2} maxLength={500} value={message} onChange={(e) => setMessage(e.target.value)} />
          <p className="muted">
            {t('incident.publicMessageHint')} {t('incident.counter', { count: message.length, max: 500 })}
          </p>
          <FieldError error={close.error} name="closingMessage" />
        </div>
        <div className="actions">
          <button type="button" className="button" onClick={onClose}>
            {t('common.cancel')}
          </button>
          <button type="submit" className="button button-danger">
            {t('incident.close')}
          </button>
        </div>
      </form>
    </Dialog>
  )
}
