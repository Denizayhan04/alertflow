import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox, FieldError } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { formatDateTime } from '../../utils/format'
import { HelpLabel } from '../../components/HelpLabel'

const emptyAction = { description: '', ownerUserId: '', dueDate: '' }

function toForm(report) {
  return {
    summary: report.summary ?? '',
    rootCause: report.rootCause ?? '',
    impact: report.impact ?? '',
    actions: report.actions.length
      ? report.actions.map((a) => ({ description: a.description ?? '', ownerUserId: a.ownerUserId ?? '', dueDate: a.dueDate ?? '' }))
      : [{ ...emptyAction }],
  }
}

function toBody(form) {
  return {
    summary: form.summary,
    rootCause: form.rootCause,
    impact: form.impact,
    // Tamamen boş önlem satırı gönderilmez.
    actions: form.actions
      .filter((a) => a.description.trim() || a.ownerUserId || a.dueDate)
      .map((a) => ({
        description: a.description,
        ownerUserId: a.ownerUserId === '' ? null : Number(a.ownerUserId),
        dueDate: a.dueDate === '' ? null : a.dueDate,
      })),
  }
}

/** Olay raporu (UC-5): taslak düzenleyici, yayımlanınca salt okunur görünüm ve PDF (FR-4.7.1-6). */
export function ReportPage() {
  const { number } = useParams()
  const client = useQueryClient()
  const key = ['report', number]
  const report = useQuery({ queryKey: key, queryFn: () => api(`/incidents/${number}/report`), retry: false })
  const create = useMutation({
    mutationFn: () => api(`/incidents/${number}/report`, { method: 'POST' }),
    onSuccess: (data) => client.setQueryData(key, data),
  })

  const data = report.data

  if (report.isError && report.error.status !== 404) return <ErrorBox error={report.error} />
  if (report.isLoading) return <p role="status">{t('common.loading')}</p>

  if (!data) {
    return (
      <section className="stack">
        <h1>{t('report.title', { number: `OLY-${number}` })}</h1>
        <p>{t('report.none')}</p>
        <ErrorBox error={create.error} />
        <div>
          <button type="button" className="button button-primary" onClick={() => create.mutate()} disabled={create.isPending}>
            {t('report.create')}
          </button>
        </div>
        <Link to={`/olaylar/${number}`}>{t('report.backToIncident')}</Link>
      </section>
    )
  }

  const i = data.incident

  return (
    <section>
      <div className="page-header">
        <h1>{t('report.title', { number: i.displayNumber })}</h1>
        <div className="actions">
          {data.status === 'PUBLISHED' && (
            <a className="button button-primary" href={`/api/v1/incidents/${number}/report/pdf`}>
              {t('report.pdf')}
            </a>
          )}
          <Link className="button" to={`/olaylar/${number}`}>
            {t('report.backToIncident')}
          </Link>
        </div>
      </div>

      <div className="card stack">
        <p>
          <strong>{i.serviceName}</strong>: {i.title}
        </p>
        <table className="table">
          <tbody>
            <tr>
              <th>{t('incident.team')}</th>
              <td>{i.teamName ?? '-'}</td>
              <th>{t('incidents.severity')}</th>
              <td>{t(`severity.${i.severity}`)}</td>
            </tr>
            <tr>
              <th>{t('incident.openedAt')}</th>
              <td>{formatDateTime(i.openedAt)}</td>
              <th>{t('incidents.alertCount')}</th>
              <td>{i.alertCount}</td>
            </tr>
            <tr>
              <th>{t('report.acknowledgedAt')}</th>
              <td>
                {formatDateTime(i.acknowledgedAt)} {i.acknowledgedBy && `(${i.acknowledgedBy})`}
              </td>
              <th>{t('report.resolvedAt')}</th>
              <td>{formatDateTime(i.resolvedAt)}</td>
            </tr>
            <tr>
              <th>MTTA</th>
              <td>{i.mttaMinutes ?? '-'} {t('report.minutes')}</td>
              <th>MTTR</th>
              <td>{i.mttrMinutes ?? '-'} {t('report.minutes')}</td>
            </tr>
          </tbody>
        </table>
        <h2>{t('incident.timeline')}</h2>
        <ul className="timeline">
          {i.timeline.map((e, n) => (
            <li key={n}>
              <span className="muted">{formatDateTime(e.at)}</span> {e.description}
            </li>
          ))}
        </ul>
      </div>

      {data.canEdit ? (
        <ReportEditor number={number} data={data} onSaved={(d) => client.setQueryData(key, d)} />
      ) : (
        <div className="card stack">
          {data.status !== 'PUBLISHED' && <p className="muted">{t('report.draftNotice')}</p>}
          <h2>{t('report.summary')}</h2>
          <p className="pre-line">{data.summary ?? '-'}</p>
          <h2>{t('report.rootCause')}</h2>
          <p className="pre-line">{data.rootCause ?? '-'}</p>
          <h2>{t('report.impact')}</h2>
          <p className="pre-line">{data.impact ?? '-'}</p>
          <h2>{t('report.actions')}</h2>
          <table className="table">
            <thead>
              <tr>
                <th>{t('report.action')}</th>
                <th>{t('report.owner')}</th>
                <th>{t('report.dueDate')}</th>
              </tr>
            </thead>
            <tbody>
              {data.actions.map((a, n) => (
                <tr key={n}>
                  <td>{a.description}</td>
                  <td>{a.ownerName ?? '-'}</td>
                  <td>{a.dueDate ? a.dueDate.split('-').reverse().join('.') : '-'}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {data.publishedAt && (
            <p className="muted">{t('report.publishedBy', { name: data.publishedBy, at: formatDateTime(data.publishedAt) })}</p>
          )}
        </div>
      )}
    </section>
  )
}

/** Taslak düzenleyici: form durumu raporun son kaydından başlar (4.7-A1: taslak eksik alanlarla kaydedilebilir). */
function ReportEditor({ number, data, onSaved }) {
  const toast = useToast()
  const [form, setForm] = useState(() => toForm(data))
  const save = useMutation({
    mutationFn: () => api(`/incidents/${number}/report`, { method: 'PUT', body: toBody(form) }),
    onSuccess: (d) => {
      onSaved(d)
      toast(t('report.saved'))
    },
  })
  const publish = useMutation({
    mutationFn: () => api(`/incidents/${number}/report/publish`, { method: 'POST', body: toBody(form) }),
    onSuccess: (d) => {
      onSaved(d)
      toast(t('report.publishedToast'))
    },
  })
  const error = publish.error ?? save.error
  const fieldError = (name) => (error?.fields?.[name] ? <p className="field-error">{error.fields[name]}</p> : null)
  const setField = (name) => (e) => setForm({ ...form, [name]: e.target.value })
  const setAction = (index, name) => (e) =>
    setForm({ ...form, actions: form.actions.map((a, n) => (n === index ? { ...a, [name]: e.target.value } : a)) })

  return (
    <form
      className="card stack"
      onSubmit={(e) => {
        e.preventDefault()
        publish.mutate()
      }}
      noValidate
    >
      <ErrorBox error={error} />
      <div className="field">
        <label htmlFor="summary">{t('report.summary')}</label>
        <textarea id="summary" rows={3} value={form.summary} onChange={setField('summary')} />
        {fieldError('summary')}
      </div>
      <div className="field">
        <label htmlFor="rootCause">{t('report.rootCause')}</label>
        <textarea id="rootCause" rows={5} value={form.rootCause} onChange={setField('rootCause')} />
        <p className="muted">{t('report.rootCauseHint', { count: form.rootCause.trim().length })}</p>
        {fieldError('rootCause')}
      </div>
      <div className="field">
        <label htmlFor="impact">{t('report.impact')}</label>
        <textarea id="impact" rows={3} value={form.impact} onChange={setField('impact')} />
        {fieldError('impact')}
      </div>
      <h2>{t('report.actions')}</h2>
      {fieldError('actions')}
      {form.actions.map((a, n) => (
        <div className="form-grid" key={n}>
          <div className="field">
            <label htmlFor={`a-desc-${n}`}>{t('report.action')}</label>
            <input id={`a-desc-${n}`} value={a.description} onChange={setAction(n, 'description')} maxLength={500} />
            {fieldError(`actions[${n}].description`)}
          </div>
          <div className="field">
            <label htmlFor={`a-owner-${n}`}>{t('report.owner')}</label>
            <select id={`a-owner-${n}`} value={a.ownerUserId} onChange={setAction(n, 'ownerUserId')}>
              <option value="">{t('common.select')}</option>
              {data.assignableUsers.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.name}
                </option>
              ))}
            </select>
            {fieldError(`actions[${n}].ownerUserId`)}
          </div>
          <div className="field">
            <HelpLabel htmlFor={`a-due-${n}`} label={t('report.dueDate')} help={t('help.dueDate')} />
            <input id={`a-due-${n}`} aria-describedby={`a-due-${n}-help`} type="date" value={a.dueDate} onChange={setAction(n, 'dueDate')} />
            {fieldError(`actions[${n}].dueDate`)}
          </div>
          <div>
            <button
              type="button"
              className="button"
              onClick={() => setForm({ ...form, actions: form.actions.filter((_, k) => k !== n) })}
              disabled={form.actions.length === 1}
            >
              {t('common.delete')}
            </button>
          </div>
        </div>
      ))}
      <div>
        <button type="button" className="button" onClick={() => setForm({ ...form, actions: [...form.actions, { ...emptyAction }] })}>
          {t('report.addAction')}
        </button>
      </div>
      <div className="actions">
        <button type="button" className="button" onClick={() => save.mutate()} disabled={save.isPending}>
          {t('report.saveDraft')}
        </button>
        <button type="submit" className="button button-primary" disabled={publish.isPending}>
          {t('report.publish')}
        </button>
      </div>
    </form>
  )
}
