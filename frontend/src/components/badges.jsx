import { t } from '../i18n'

// UI-8, PRD 10.5: renk her zaman metin ve simgeyle birlikte.
const SEVERITY = {
  CRITICAL: ['badge-critical', '▲'],
  WARNING: ['badge-warning', '■'],
  INFO: ['badge-info', 'ⓘ'],
}

const IMPACT = {
  MAJOR_OUTAGE: ['badge-critical', '▲'],
  PARTIAL_OUTAGE: ['badge-partial', '◆'],
  DEGRADED_PERFORMANCE: ['badge-warning', '■'],
  OPERATIONAL: ['badge-ok', '●'],
}

export function SeverityBadge({ severity }) {
  const [cls, icon] = SEVERITY[severity] ?? ['', '']
  return (
    <span className={`badge ${cls}`}>
      <span aria-hidden="true">{icon}</span> {t(`severity.${severity}`)}
    </span>
  )
}

export function StatusBadge({ status }) {
  const cls = status === 'RESOLVED' ? 'badge-ok' : status === 'TRIGGERED' ? 'badge-critical' : 'badge-info'
  return <span className={`badge ${cls}`}>{t(`incidentStatus.${status}`)}</span>
}

export function ImpactBadge({ impact }) {
  if (!impact) return null
  const [cls, icon] = IMPACT[impact] ?? ['', '']
  return (
    <span className={`badge ${cls}`}>
      <span aria-hidden="true">{icon}</span> {t(`impact.${impact}`)}
    </span>
  )
}

export function UnansweredBadge() {
  return (
    <span className="badge badge-critical">
      <span aria-hidden="true">!</span> {t('incidents.unanswered')}
    </span>
  )
}
