import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ConfirmDialog, ErrorBox } from '../../components/ui'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'
import { HelpLabel } from '../../components/HelpLabel'

/** Yükseltme kuralı (UC-12, PRD 7.12). Kademe 1 her zaman ekibin o anki nöbetçisidir. */
export function PolicyEditor({ serviceId }) {
  const policy = useQuery({
    queryKey: ['policy', serviceId],
    queryFn: () => api(`/admin/services/${serviceId}/escalation-policy`),
  })
  if (policy.isError) return <ErrorBox error={policy.error} />
  if (!policy.data) return <p role="status">{t('common.loading')}</p>
  return <PolicyForm key={JSON.stringify(policy.data)} serviceId={serviceId} policy={policy.data} />
}

function PolicyForm({ serviceId, policy }) {
  const client = useQueryClient()
  const toast = useToast()
  const [repeat, setRepeat] = useState(policy.finalLevelRepeatCount)
  const [levels, setLevels] = useState(
    policy.levels.map((l) => ({ waitMinutes: l.waitMinutes, targetUserIds: l.targets.map((p) => p.id) })),
  )
  const [askSingle, setAskSingle] = useState(false)

  const save = useMutation({
    mutationFn: (confirmSingleLevel) =>
      api(`/admin/services/${serviceId}/escalation-policy`, {
        method: 'PUT',
        body: {
          finalLevelRepeatCount: Number(repeat),
          levels: levels.map((l, i) => ({
            waitMinutes: Number(l.waitMinutes),
            targetUserIds: i === 0 ? [] : l.targetUserIds,
          })),
          confirmSingleLevel,
        },
      }),
    onSuccess: (data) => {
      setAskSingle(false)
      client.setQueryData(['policy', serviceId], data)
      toast(t('policy.saved'))
    },
    onError: (error) => {
      if (error.detail?.singleLevel) setAskSingle(true)
    },
  })

  const update = (index, patch) => setLevels((ls) => ls.map((l, i) => (i === index ? { ...l, ...patch } : l)))

  return (
    <div className="stack">
      {policy.supervisors.length === 0 && (
        <p className="alert alert-warning" role="status">
          {t('policy.noSupervisors')}
        </p>
      )}
      {save.error && !askSingle && <ErrorBox error={save.error} />}
      {levels.map((level, index) => (
        <fieldset key={index} className="card stack">
          <legend>{t('policy.level', { n: index + 1 })}</legend>
          {index === 0 ? (
            <p>{t('policy.level1Target')}</p>
          ) : (
            <div className="checks">
              {policy.supervisors.map((p) => (
                <label key={p.id}>
                  <input
                    type="checkbox"
                    checked={level.targetUserIds.includes(p.id)}
                    onChange={() =>
                      update(index, {
                        targetUserIds: level.targetUserIds.includes(p.id)
                          ? level.targetUserIds.filter((x) => x !== p.id)
                          : [...level.targetUserIds, p.id],
                      })
                    }
                  />
                  {p.name}
                </label>
              ))}
            </div>
          )}
          <div className="form-grid">
            <div className="field">
              <HelpLabel htmlFor={`wait-${index}`} label={t('policy.wait')} help={t('help.policyWait')} />
              <input
                id={`wait-${index}`}
                aria-describedby={`wait-${index}-help`}
                type="number"
                min={1}
                max={60}
                value={level.waitMinutes}
                onChange={(e) => update(index, { waitMinutes: e.target.value })}
              />
            </div>
            {index > 0 && (
              <div className="actions">
                <button
                  type="button"
                  className="button"
                  onClick={() => setLevels((ls) => ls.filter((_, i) => i !== index))}
                >
                  {t('policy.removeLevel')}
                </button>
              </div>
            )}
          </div>
        </fieldset>
      ))}
      <div className="form-grid">
        <div className="field">
          <HelpLabel htmlFor="repeat" label={t('policy.repeat')} help={t('help.policyRepeat')} />
          <input id="repeat" aria-describedby="repeat-help" type="number" min={0} max={5} value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </div>
        <div className="actions">
          {levels.length < 5 && (
            <button
              type="button"
              className="button"
              onClick={() => setLevels((ls) => [...ls, { waitMinutes: 5, targetUserIds: [] }])}
            >
              {t('policy.addLevel')}
            </button>
          )}
          <button
            type="button"
            className="button button-primary"
            disabled={save.isPending}
            onClick={() => save.mutate(false)}
          >
            {t('common.save')}
          </button>
        </div>
      </div>
      {askSingle && (
        <ConfirmDialog
          title={t('policy.singleTitle')}
          busy={save.isPending}
          onConfirm={() => save.mutate(true)}
          onCancel={() => setAskSingle(false)}
        >
          <p>{save.error?.message}</p>
        </ConfirmDialog>
      )}
    </div>
  )
}
