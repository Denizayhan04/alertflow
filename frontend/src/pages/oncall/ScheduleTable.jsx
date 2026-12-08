import { formatDateTime } from '../../utils/format'
import { t } from '../../i18n'

/** Takvim dilimleri (FR-4.11.5); nöbetçisiz aralık vurgulanır. */
export function ScheduleTable({ segments }) {
  return (
    <table className="table">
      <thead>
        <tr>
          <th>{t('oncall.from')}</th>
          <th>{t('oncall.to')}</th>
          <th>{t('oncall.person')}</th>
          <th>{t('oncall.source')}</th>
        </tr>
      </thead>
      <tbody>
        {segments.map((seg) => (
          <tr key={seg.startsAt}>
            <td>{formatDateTime(seg.startsAt)}</td>
            <td>{formatDateTime(seg.endsAt)}</td>
            <td>{seg.userName ?? <strong>{t('oncall.nobody')}</strong>}</td>
            <td>{seg.source ? t(`oncall.source.${seg.source}`) : ''}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
