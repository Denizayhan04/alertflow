import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox, FieldError } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { HelpLabel } from '../../components/HelpLabel'

/** Servis ekleme/düzenleme formu (FR-4.13.1). `service` verilirse düzenler. */
export function ServiceForm({ service, onDone }) {
  const client = useQueryClient()
  const toast = useToast()
  const teams = useQuery({ queryKey: ['teams'], queryFn: () => api('/teams') })
  const [form, setForm] = useState({
    name: service?.name ?? '',
    description: service?.description ?? '',
    teamId: service?.teamId ?? '',
    integrationType: service?.integrationType ?? 'ALERTMANAGER',
    showOnStatusPage: service?.showOnStatusPage ?? true,
  })

  const save = useMutation({
    mutationFn: () =>
      api(service ? `/admin/services/${service.id}` : '/admin/services', {
        method: service ? 'PATCH' : 'POST',
        body: { ...form, teamId: form.teamId === '' ? null : Number(form.teamId) },
      }),
    onSuccess: (saved) => {
      client.invalidateQueries({ queryKey: ['services'] })
      client.setQueryData(['service', String(saved.id)], saved)
      toast(service ? t('common.saved') : t('services.created'))
      onDone(saved)
    },
  })

  const set = (name) => (e) =>
    setForm({ ...form, [name]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })

  return (
    <form
      className="card stack"
      onSubmit={(e) => {
        e.preventDefault()
        save.mutate()
      }}
      noValidate
    >
      {save.error && Object.keys(save.error.fields).length === 0 && <ErrorBox error={save.error} />}
      <div className="form-grid">
        <div className="field">
          <label htmlFor="svc-name">{t('services.name')}</label>
          <input id="svc-name" value={form.name} onChange={set('name')} />
          <FieldError error={save.error} name="name" />
        </div>
        <div className="field">
          <label htmlFor="svc-team">{t('services.team')}</label>
          <select id="svc-team" value={form.teamId} onChange={set('teamId')}>
            <option value="">{t('common.select')}</option>
            {(teams.data ?? []).map((team) => (
              <option key={team.id} value={team.id}>
                {team.name}
              </option>
            ))}
          </select>
          <FieldError error={save.error} name="teamId" />
        </div>
        <div className="field">
          <HelpLabel htmlFor="svc-type" label={t('services.integrationType')} help={t('help.integrationType')} />
          <select id="svc-type" aria-describedby="svc-type-help" value={form.integrationType} onChange={set('integrationType')}>
            <option value="ALERTMANAGER">{t('integration.ALERTMANAGER')}</option>
            <option value="GENERIC">{t('integration.GENERIC')}</option>
          </select>
        </div>
      </div>
      <div className="field">
        <label htmlFor="svc-desc">{t('services.description')}</label>
        <textarea id="svc-desc" rows={2} value={form.description ?? ''} onChange={set('description')} />
        <FieldError error={save.error} name="description" />
      </div>
      <label className="checks">
        <input type="checkbox" checked={form.showOnStatusPage} onChange={set('showOnStatusPage')} />
        {t('services.showOnStatusPage')}
      </label>
      <div className="actions">
        <button type="button" className="button" onClick={() => onDone(null)}>
          {t('common.cancel')}
        </button>
        <button type="submit" className="button button-primary" disabled={save.isPending}>
          {t('common.save')}
        </button>
      </div>
    </form>
  )
}
