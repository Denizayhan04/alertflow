import { useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ConfirmDialog, ErrorBox } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { CopyButton } from './CopyButton'
import { KeyNotice } from './KeyNotice'
import { PolicyEditor } from './PolicyEditor'
import { ServiceForm } from './ServiceForm'

const TABS = ['general', 'policy', 'integration']

/** Servis detayı (PRD 10.1): Genel, Yükseltme Kuralı, Entegrasyon sekmeleri. */
export function ServiceDetailPage() {
  const { id } = useParams()
  const service = useQuery({ queryKey: ['service', id], queryFn: () => api(`/admin/services/${id}`) })
  const [tab, setTab] = useState('general')

  if (service.isError) return <ErrorBox error={service.error} />
  if (!service.data) return <p role="status">{t('common.loading')}</p>

  return (
    <section>
      <div className="page-header">
        <h1>
          {service.data.name} {!service.data.active && <span className="badge">{t('services.inactive')}</span>}
        </h1>
      </div>
      <div className="tabs" role="tablist">
        {TABS.map((name) => (
          <button key={name} type="button" role="tab" aria-selected={tab === name} onClick={() => setTab(name)}>
            {t(`services.tab.${name}`)}
          </button>
        ))}
      </div>
      {tab === 'general' && <GeneralTab service={service.data} />}
      {tab === 'policy' && <PolicyEditor serviceId={id} />}
      {tab === 'integration' && <IntegrationTab service={service.data} />}
    </section>
  )
}

function GeneralTab({ service }) {
  const client = useQueryClient()
  const toast = useToast()
  const navigate = useNavigate()
  const [editKey, setEditKey] = useState(0)
  const [deleting, setDeleting] = useState(false)

  const toggle = useMutation({
    mutationFn: () => api(`/admin/services/${service.id}/${service.active ? 'deactivate' : 'activate'}`, { method: 'POST' }),
    onSuccess: (saved) => {
      client.setQueryData(['service', String(service.id)], saved)
      client.invalidateQueries({ queryKey: ['services'] })
      toast(saved.active ? t('services.activated') : t('services.deactivated'))
    },
  })

  const remove = useMutation({
    mutationFn: () => api(`/admin/services/${service.id}`, { method: 'DELETE' }),
    onSuccess: () => {
      client.invalidateQueries({ queryKey: ['services'] })
      toast(t('services.deletedMsg'))
      navigate('/servisler')
    },
    onSettled: () => setDeleting(false),
  })

  return (
    <div className="stack">
      <ServiceForm key={editKey} service={service} onDone={() => setEditKey((k) => k + 1)} />
      <ErrorBox error={toggle.error ?? remove.error} />
      <div className="actions">
        <button type="button" className="button" onClick={() => toggle.mutate()} disabled={toggle.isPending}>
          {service.active ? t('services.deactivate') : t('services.activate')}
        </button>
        <button type="button" className="button button-danger" onClick={() => setDeleting(true)}>
          {t('services.delete')}
        </button>
      </div>
      {deleting && (
        <ConfirmDialog
          title={t('services.deleteTitle', { name: service.name })}
          confirmLabel={t('services.delete')}
          danger
          busy={remove.isPending}
          onConfirm={() => remove.mutate()}
          onCancel={() => setDeleting(false)}
        >
          <p>{t('services.deleteText')}</p>
        </ConfirmDialog>
      )}
    </div>
  )
}

/** Webhook adresi, örnek yapılandırma ve anahtar yenileme (FR-4.13.5, 4.13-A2). */
function IntegrationTab({ service }) {
  const client = useQueryClient()
  const [confirming, setConfirming] = useState(false)
  const [rotated, setRotated] = useState(null)

  const rotate = useMutation({
    mutationFn: () => api(`/admin/services/${service.id}/rotate-key`, { method: 'POST' }),
    onSuccess: (saved) => {
      setRotated(saved)
      client.setQueryData(['service', String(service.id)], { ...saved, key: null })
    },
    onSettled: () => setConfirming(false),
  })

  const keyText = rotated?.key ?? `${service.keyHint}…`
  const sample =
    service.integrationType === 'ALERTMANAGER'
      ? `route:
  receiver: alertflow
receivers:
  - name: alertflow
    webhook_configs:
      - url: ${service.webhookUrl}
        send_resolved: true
        http_config:
          authorization:
            type: Bearer
            credentials: ${keyText}`
      : `curl -X POST ${service.webhookUrl} \\
  -H "Authorization: Bearer ${keyText}" -H "Content-Type: application/json" \\
  -d '{"dedupKey":"disk-db1","title":"Disk doluluk %90","severity":"warning","status":"firing"}'`

  return (
    <div className="stack">
      {rotated && <KeyNotice service={rotated} onClose={() => setRotated(null)} />}
      <div className="card stack">
        <div className="field">
          <span>{t('services.webhookUrl')}</span>
          <p className="code">{service.webhookUrl}</p>
          <div className="actions">
            <CopyButton text={service.webhookUrl} />
          </div>
        </div>
        <p>
          {t('services.keyHint')}: <code>{service.keyHint}…</code>
        </p>
        <div>
          <span>{t('services.sample')}</span>
          <p className="code">{sample}</p>
          <div className="actions">
            <CopyButton text={sample} />
          </div>
        </div>
        <ErrorBox error={rotate.error} />
        <div className="actions">
          <button type="button" className="button button-danger" onClick={() => setConfirming(true)}>
            {t('services.rotateKey')}
          </button>
        </div>
      </div>
      {confirming && (
        <ConfirmDialog
          title={t('services.rotateKey')}
          confirmLabel={t('services.rotateKey')}
          danger
          busy={rotate.isPending}
          onConfirm={() => rotate.mutate()}
          onCancel={() => setConfirming(false)}
        >
          <p>{t('services.rotateText')}</p>
        </ConfirmDialog>
      )}
    </div>
  )
}
