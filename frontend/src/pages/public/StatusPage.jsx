import { Link, Route, Routes } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ImpactBadge } from '../../components/badges'
import { t } from '../../i18n'
import { formatDateTime, formatTime } from '../../utils/format'
import { SubscribeConfirmPage, SubscribePage, UnsubscribePage } from './SubscriptionPages'

const BANNER = {
  OPERATIONAL: 'badge-ok',
  DEGRADED_PERFORMANCE: 'badge-warning',
  PARTIAL_OUTAGE: 'badge-partial',
  MAJOR_OUTAGE: 'badge-critical',
}

/**
 * Durum sayfası (UC-7, PRD 7.9, Şekil 6c). Giriş gerektirmez, panel kodundan bağımsız lazy paket (PERF-3).
 * 60 sn'de bir yoklar; istek başarısızsa son veri kalır ve uyarı çıkar (4.9-A2).
 */
export default function StatusPage() {
  return (
    <main className="public-page">
      <p className="brand">AlertFlow</p>
      <Routes>
        <Route index element={<Status />} />
        <Route path="abone" element={<SubscribePage />} />
        <Route path="abonelik-onay" element={<SubscribeConfirmPage />} />
        <Route path="abonelik-iptal" element={<UnsubscribePage />} />
      </Routes>
    </main>
  )
}

function Status() {
  const status = useQuery({
    queryKey: ['public-status'],
    queryFn: () => api('/public/status', { skipUnauthorizedRedirect: true }),
    refetchInterval: 60_000,
    retry: false,
  })
  const data = status.data

  return (
    <>
      <div className="page-header">
        <h1>{t('status.title')}</h1>
        <Link className="button button-primary" to="/durum/abone">
          {t('statusPage.subscribe')}
        </Link>
      </div>
      {status.isError && (
        <p className="alert alert-warning" role="alert">
          {t('statusPage.stale')}
        </p>
      )}
      {!data ? (
        !status.isError && <p role="status">{t('common.loading')}</p>
      ) : (
        <div className="stack">
          <p className={`alert status-banner ${BANNER[data.overallStatus] ?? ''}`} role="status">
            <ImpactBadge impact={data.overallStatus} /> <strong>{data.overallText}</strong>
          </p>

          <section>
            <h2>{t('statusPage.services')}</h2>
            <ul className="status-list">
              {data.services.map((s) => (
                <li key={s.name}>
                  <span>{s.name}</span>
                  <ImpactBadge impact={s.status} />
                </li>
              ))}
            </ul>
          </section>

          {data.ongoing.length > 0 && (
            <section>
              <h2>{t('statusPage.ongoing')}</h2>
              {data.ongoing.map((o, index) => (
                <article key={index} className="status-card stack">
                  <p>
                    <strong>{o.service}</strong> · {o.stage}
                    <br />
                    <span className="muted">{t('statusPage.started', { time: formatDateTime(o.startedAt) })}</span>
                  </p>
                  {o.updates.map((u, i) => (
                    <p key={i}>
                      <span className="muted">
                        {formatDateTime(u.at)} · {u.stage}
                      </span>
                      <br />
                      {u.message}
                    </p>
                  ))}
                </article>
              ))}
            </section>
          )}

          <section>
            <h2>{t('statusPage.recent')}</h2>
            {data.recent.length === 0 ? (
              <p className="muted">{t('statusPage.noRecent')}</p>
            ) : (
              data.recent.map((r, index) => (
                <article key={index} className="status-card stack">
                  <p>
                    <strong>{r.service}</strong>
                    <br />
                    <span className="muted">
                      {t('statusPage.resolved', { start: formatDateTime(r.startedAt), end: formatDateTime(r.resolvedAt) })}
                    </span>
                  </p>
                  {r.messages.map((m, i) => (
                    <p key={i}>
                      <span className="muted">{formatDateTime(m.at)}</span>
                      <br />
                      {m.message}
                    </p>
                  ))}
                </article>
              ))
            )}
          </section>

          <p className="muted">
            {t('statusPage.lastUpdated', { time: formatTime(data.generatedAt) })} · {t('statusPage.refreshNote')}
          </p>
        </div>
      )}
    </>
  )
}
