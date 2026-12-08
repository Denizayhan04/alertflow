import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { SeverityBadge, StatusBadge, UnansweredBadge } from '../../components/badges'
import { ErrorBox } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { formatDateTime } from '../../utils/format'

const FILTERS = [
  ['all', 'incidents.filterAll'],
  ['triggered', 'incidents.filterTriggered'],
  ['acknowledged', 'incidents.filterAcknowledged'],
]

/** Olay panosu (PRD 10.2, Şekil 5a): yalnızca açık olaylar, 15 sn'de bir yenilenir (UI-13). */
export function IncidentsPage() {
  const client = useQueryClient()
  const toast = useToast()
  const [filter, setFilter] = useState('all')
  const [page, setPage] = useState(0)
  const incidents = useQuery({
    queryKey: ['incidents', filter, page],
    queryFn: () => api(`/incidents?filter=${filter}&page=${page}&size=25`),
    refetchInterval: 15_000,
  })
  const acknowledge = useMutation({
    mutationFn: (number) => api(`/incidents/${number}/acknowledge`, { method: 'POST' }),
    onSuccess: (detail) => toast(t('incidents.acknowledged', { number: detail.displayNumber })),
    onSettled: () => client.invalidateQueries({ queryKey: ['incidents'] }),
  })
  const data = incidents.data
  const pages = data ? Math.max(1, Math.ceil(data.total / data.size)) : 1

  return (
    <section>
      <div className="page-header">
        <h1>{t('incidents.title', { count: data?.total ?? 0 })}</h1>
        <div className="tabs" role="tablist" aria-label={t('incidents.filter')}>
          {FILTERS.map(([value, key]) => (
            <button
              key={value}
              type="button"
              role="tab"
              aria-selected={filter === value}
              onClick={() => {
                setFilter(value)
                setPage(0)
              }}
            >
              {t(key)}
            </button>
          ))}
        </div>
      </div>
      <ErrorBox error={incidents.error ?? acknowledge.error} />
      {!data ? (
        <p role="status">{t('common.loading')}</p>
      ) : data.items.length === 0 ? (
        <p className="muted">{t('incidents.empty')}</p>
      ) : (
        <table className="table">
          <thead>
            <tr>
              <th>{t('incidents.no')}</th>
              <th>{t('incidents.service')}</th>
              <th>{t('incidents.titleCol')}</th>
              <th>{t('incidents.severity')}</th>
              <th>{t('incidents.status')}</th>
              <th>{t('incidents.openedAt')}</th>
              <th>{t('incidents.owner')}</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((i) => (
              <tr key={i.number}>
                <td>
                  <Link to={`/olaylar/${i.number}`}>{i.displayNumber}</Link>
                </td>
                <td>{i.serviceName}</td>
                <td>{i.title}</td>
                <td>
                  <SeverityBadge severity={i.severity} />
                </td>
                <td>
                  <StatusBadge status={i.status} /> {i.unanswered && <UnansweredBadge />}
                </td>
                <td>{formatDateTime(i.openedAt)}</td>
                <td>
                  {i.acknowledgedBy ??
                    (i.canAcknowledge ? (
                      <button
                        type="button"
                        className="button button-primary"
                        disabled={acknowledge.isPending}
                        onClick={() => acknowledge.mutate(i.number)}
                      >
                        {t('incidents.acknowledge')}
                      </button>
                    ) : null)}
                </td>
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
    </section>
  )
}
