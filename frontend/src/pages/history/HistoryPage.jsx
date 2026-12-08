import { useState } from 'react'
import { Link } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import { useAuth } from '../../auth/useAuth'
import { hasAnyRole, ROLES } from '../../auth/roles'
import { SeverityBadge, StatusBadge } from '../../components/badges'
import { ErrorBox } from '../../components/ui'
import { t } from '../../i18n'
import { formatDateTime, formatNumber } from '../../utils/format'

const SEVERITIES = ['CRITICAL', 'WARNING', 'INFO']
const STATUSES = ['TRIGGERED', 'ACKNOWLEDGED', 'INVESTIGATING', 'IDENTIFIED', 'MONITORING', 'RESOLVED']
const EMPTY = { from: '', to: '', serviceId: '', teamId: '', severity: '', status: '' }

function query(params) {
  const q = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v !== '' && v !== null && v !== undefined) q.set(k, v)
  })
  return q.toString()
}

function minutes(value) {
  return value === null || value === undefined ? '–' : t('history.minutes', { value: formatNumber(value) })
}

/** Olay geçmişi ve nöbet yükü (PRD 10.1 /gecmis, FR-4.8.x). Yalnızca SA ve SUP. */
export function HistoryPage() {
  const [tab, setTab] = useState('incidents')
  const [draft, setDraft] = useState(EMPTY)
  const [applied, setApplied] = useState(EMPTY)
  const [page, setPage] = useState(0)

  return (
    <section>
      <div className="page-header">
        <h1>{t('menu.history')}</h1>
        <div className="tabs" role="tablist">
          {['incidents', 'load'].map((value) => (
            <button key={value} type="button" role="tab" aria-selected={tab === value} onClick={() => setTab(value)}>
              {t(`history.tab.${value}`)}
            </button>
          ))}
        </div>
      </div>
      <Filters
        draft={draft}
        setDraft={setDraft}
        onlyDates={tab === 'load'}
        onApply={() => {
          setApplied(draft)
          setPage(0)
        }}
      />
      {tab === 'incidents' ? (
        <Incidents filters={applied} page={page} setPage={setPage} />
      ) : (
        <Load filters={applied} />
      )}
    </section>
  )
}

function Filters({ draft, setDraft, onlyDates, onApply }) {
  const { user } = useAuth()
  // Servis listesi yalnızca SA'ya açık (PRD 9: /admin/services); SUP servis süzgecini görmez.
  const canListServices = hasAnyRole(user, [ROLES.SYSTEM_ADMIN])
  const services = useQuery({
    queryKey: ['services'],
    queryFn: () => api('/admin/services'),
    enabled: canListServices && !onlyDates,
  })
  const teams = useQuery({ queryKey: ['teams'], queryFn: () => api('/teams'), enabled: !onlyDates })
  const set = (name) => (e) => setDraft({ ...draft, [name]: e.target.value })

  return (
    <form
      className="card form-grid"
      onSubmit={(e) => {
        e.preventDefault()
        onApply()
      }}
    >
      <div className="field">
        <label htmlFor="h-from">{t('history.from')}</label>
        <input id="h-from" type="date" value={draft.from} onChange={set('from')} />
      </div>
      <div className="field">
        <label htmlFor="h-to">{t('history.to')}</label>
        <input id="h-to" type="date" value={draft.to} onChange={set('to')} />
      </div>
      {!onlyDates && (
        <>
          {canListServices && (
            <div className="field">
              <label htmlFor="h-service">{t('history.service')}</label>
              <select id="h-service" value={draft.serviceId} onChange={set('serviceId')}>
                <option value="">{t('history.all')}</option>
                {(services.data ?? []).map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </div>
          )}
          <div className="field">
            <label htmlFor="h-team">{t('history.team')}</label>
            <select id="h-team" value={draft.teamId} onChange={set('teamId')}>
              <option value="">{t('history.all')}</option>
              {(teams.data ?? []).map((x) => (
                <option key={x.id} value={x.id}>
                  {x.name}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="h-severity">{t('history.severity')}</label>
            <select id="h-severity" value={draft.severity} onChange={set('severity')}>
              <option value="">{t('history.all')}</option>
              {SEVERITIES.map((s) => (
                <option key={s} value={s}>
                  {t(`severity.${s}`)}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="h-status">{t('history.status')}</label>
            <select id="h-status" value={draft.status} onChange={set('status')}>
              <option value="">{t('history.all')}</option>
              {STATUSES.map((s) => (
                <option key={s} value={s}>
                  {t(`incidentStatus.${s}`)}
                </option>
              ))}
            </select>
          </div>
        </>
      )}
      <div className="field">
        <button type="submit" className="button button-primary">
          {t('history.apply')}
        </button>
      </div>
      <p className="muted">{t('history.defaultRange')}</p>
    </form>
  )
}

function Incidents({ filters, page, setPage }) {
  const qs = query(filters)
  const summary = useQuery({ queryKey: ['history-summary', qs], queryFn: () => api(`/history/summary?${qs}`) })
  const list = useQuery({
    queryKey: ['history-incidents', qs, page],
    queryFn: () => api(`/history/incidents?${query({ ...filters, page })}`),
  })
  const error = list.error ?? summary.error
  const data = list.data
  const pages = data ? Math.max(1, Math.ceil(data.total / data.size)) : 1

  return (
    <>
      <ErrorBox error={error} />
      {summary.data && (
        <div className="detail-grid">
          <div className="card">
            <p className="muted">{t('history.total')}</p>
            <strong>{formatNumber(summary.data.total)}</strong>
          </div>
          <div className="card">
            <p className="muted">{t('history.escalatedRate')}</p>
            <strong>%{formatNumber(summary.data.escalatedRate)}</strong>
          </div>
          {summary.data.teams.map((team) => (
            <div className="card" key={team.teamName}>
              <p className="muted">{team.teamName}</p>
              <p>
                {t('history.mtta')}: {minutes(team.avgMttaMinutes)}
              </p>
              <p>
                {t('history.mttr')}: {minutes(team.avgMttrMinutes)}
              </p>
            </div>
          ))}
        </div>
      )}
      {!data ? (
        !error && <p role="status">{t('common.loading')}</p>
      ) : data.items.length === 0 ? (
        <p className="muted">{t('history.empty')}</p>
      ) : (
        <table className="table">
          <thead>
            <tr>
              <th>{t('incidents.no')}</th>
              <th>{t('incidents.service')}</th>
              <th>{t('incidents.severity')}</th>
              <th>{t('incidents.status')}</th>
              <th>{t('incidents.openedAt')}</th>
              <th>{t('history.mtta')}</th>
              <th>{t('history.mttr')}</th>
              <th>{t('history.report')}</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((i) => (
              <tr key={i.number}>
                <td>
                  <Link to={`/olaylar/${i.number}`}>{i.displayNumber}</Link>
                </td>
                <td>{i.serviceName}</td>
                <td>
                  <SeverityBadge severity={i.severity} />
                </td>
                <td>
                  <StatusBadge status={i.status} />
                </td>
                <td>{formatDateTime(i.openedAt)}</td>
                <td>{minutes(i.mttaMinutes)}</td>
                <td>{minutes(i.mttrMinutes)}</td>
                <td>{t(`history.reportStatus.${i.reportStatus ?? 'NONE'}`)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {pages > 1 && (
        <nav className="pager" aria-label={t('common.pages')}>
          <button type="button" className="button" disabled={page === 0} onClick={() => setPage(page - 1)}>
            {t('common.prev')}
          </button>
          <span>{t('common.pageOf', { page: page + 1, pages })}</span>
          <button type="button" className="button" disabled={page >= pages - 1} onClick={() => setPage(page + 1)}>
            {t('common.next')}
          </button>
        </nav>
      )}
    </>
  )
}

function Load({ filters }) {
  const qs = query({ from: filters.from, to: filters.to })
  const load = useQuery({ queryKey: ['history-load', qs], queryFn: () => api(`/history/on-call-load?${qs}`) })

  return (
    <>
      <ErrorBox error={load.error} />
      <p className="muted">{t('history.loadNote')}</p>
      {!load.data ? (
        !load.error && <p role="status">{t('common.loading')}</p>
      ) : load.data.length === 0 ? (
        <p className="muted">{t('history.loadEmpty')}</p>
      ) : (
        <table className="table">
          <thead>
            <tr>
              <th>{t('history.person')}</th>
              <th>{t('history.onCallHours')}</th>
              <th>{t('history.notifications')}</th>
              <th>{t('history.nightNotifications')}</th>
            </tr>
          </thead>
          <tbody>
            {load.data.map((row) => (
              <tr key={row.userId}>
                <td>{row.name}</td>
                <td>{formatNumber(row.onCallHours)}</td>
                <td>{formatNumber(row.notifications)}</td>
                <td>{formatNumber(row.nightNotifications)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}
