import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import { ErrorBox, FieldError } from '../../components/ui'
import { usePaged } from '../../components/usePaged'
import { useToast } from '../../components/toastContext'
import { t } from '../../i18n'

/** Ekipler (UC-15, PRD 7.15). */
export function TeamsPage() {
  const client = useQueryClient()
  const toast = useToast()
  const navigate = useNavigate()
  const teams = useQuery({ queryKey: ['teams'], queryFn: () => api('/teams') })
  const [name, setName] = useState('')
  const { rows, pager } = usePaged(teams.data ?? [])

  const create = useMutation({
    mutationFn: () => api('/admin/teams', { method: 'POST', body: { name } }),
    onSuccess: (team) => {
      client.invalidateQueries({ queryKey: ['teams'] })
      toast(t('teams.created'))
      navigate(`/ekipler/${team.id}`)
    },
  })

  return (
    <section>
      <div className="page-header">
        <h1>{t('menu.teams')}</h1>
      </div>
      <form
        className="card form-grid"
        onSubmit={(e) => {
          e.preventDefault()
          create.mutate()
        }}
        noValidate
      >
        <div className="field">
          <label htmlFor="team-name">{t('teams.newName')}</label>
          <input id="team-name" value={name} onChange={(e) => setName(e.target.value)} />
          <FieldError error={create.error} name="name" />
        </div>
        <div className="actions">
          <button type="submit" className="button button-primary" disabled={create.isPending}>
            {t('teams.add')}
          </button>
        </div>
      </form>
      {create.error && Object.keys(create.error.fields).length === 0 && <ErrorBox error={create.error} />}
      <table className="table">
        <thead>
          <tr>
            <th>{t('teams.name')}</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((team) => (
            <tr key={team.id}>
              <td>
                <Link to={`/ekipler/${team.id}`}>{team.name}</Link>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {pager}
    </section>
  )
}
