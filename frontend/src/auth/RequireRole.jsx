import { Navigate, useLocation } from 'react-router'
import { useAuth } from './useAuth'
import { hasAnyRole } from './roles'
import { t } from '../i18n'

/**
 * Rol tabanlı rota koruması (PRD 10.6). Giriş yoksa /giris'e, rol yetmiyorsa 403 mesajı.
 * Arayüzde gizlemek yetkilendirme sayılmaz; asıl kontrol sunucudadır (SEC-3).
 */
export function RequireRole({ roles, children }) {
  const { user, loading } = useAuth()
  const location = useLocation()

  if (loading) return <p role="status">{t('common.loading')}</p>
  if (!user) return <Navigate to="/giris" replace state={{ from: location.pathname + location.search }} />
  if (!hasAnyRole(user, roles)) {
    return (
      <section aria-labelledby="forbidden-title" className="page">
        <h1 id="forbidden-title">{t('error.forbidden')}</h1>
      </section>
    )
  }
  return children
}
