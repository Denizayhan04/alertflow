import { useState } from 'react'
import { Link } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox } from '../../components/ui'
import { usePaged } from '../../components/usePaged'
import { t } from '../../i18n'
import { ServiceForm } from './ServiceForm'
import { KeyNotice } from './KeyNotice'

/** Servisler (UC-13, PRD 7.13). */
export function ServicesPage() {
  const services = useQuery({ queryKey: ['services'], queryFn: () => api('/admin/services') })
  const [adding, setAdding] = useState(false)
  const [created, setCreated] = useState(null)
  const { rows, pager } = usePaged(services.data ?? [])

  return (
    <section className="stack">
      <div className="page-header">
        <h1>{t('menu.services')}</h1>
        <button type="button" className="button button-primary" onClick={() => setAdding(true)}>
          {t('services.add')}
        </button>
      </div>
      {created && <KeyNotice service={created} onClose={() => setCreated(null)} />}
      {adding && (
        <ServiceForm
          onDone={(service) => {
            setAdding(false)
            if (service) setCreated(service)
          }}
        />
      )}
      {services.isError && <ErrorBox error={services.error} />}
      <table className="table">
        <thead>
          <tr>
            <th>{t('services.name')}</th>
            <th>{t('services.team')}</th>
            <th>{t('services.integrationType')}</th>
            <th>{t('services.state')}</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((s) => (
            <tr key={s.id}>
              <td>
                <Link to={`/servisler/${s.id}`}>{s.name}</Link>
              </td>
              <td>{s.teamName}</td>
              <td>{t(`integration.${s.integrationType}`)}</td>
              <td>{s.active ? t('services.active') : t('services.inactive')}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {pager}
    </section>
  )
}
