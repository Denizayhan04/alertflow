import { NavLink, Link, Outlet, useNavigate } from 'react-router'
import { CalendarClock, CircleUser, History, LogOut, Server, Siren, TriangleAlert, UserCog, Users } from 'lucide-react'
import { useAuth } from '../auth/useAuth'
import { hasAnyRole, ROLES } from '../auth/roles'
import { MENU } from './menu'
import { t } from '../i18n'

const ICONS = { Siren, CalendarClock, History, Server, Users, UserCog, CircleUser }

/** Panel düzeni: üst çubuk (UI-2), role göre sol menü (UI-1), Telegram uyarısı (FR-4.1.10). */
export function PanelLayout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const items = MENU.filter((item) => hasAnyRole(user, item.roles))
  const needsTelegram =
    !user.telegramLinked && hasAnyRole(user, [ROLES.ON_CALL_ENGINEER, ROLES.SUPERVISOR])

  async function handleLogout() {
    await logout()
    navigate('/giris', { replace: true })
  }

  return (
    <div className="panel">
      <header className="topbar">
        <span className="brand">{t('app.name')}</span>
        <div className="topbar-user">
          <span className="user-name">
            {user.firstName} {user.lastName}
          </span>
          <span className="user-roles">{user.roles.map((r) => t(`role.${r}`)).join(', ')}</span>
          <button type="button" className="button button-ghost" onClick={handleLogout}>
            <LogOut aria-hidden="true" size={16} />
            {t('common.logout')}
          </button>
        </div>
      </header>
      {needsTelegram && (
        <div className="banner banner-warning" role="status">
          <TriangleAlert aria-hidden="true" size={16} />
          <span>{t('telegram.notLinked')}</span>
          <Link to="/hesabim">{t('telegram.goToAccount')}</Link>
        </div>
      )}
      <div className="panel-body">
        <nav className="sidebar" aria-label={t('menu.label')}>
          <ul>
            {items.map((item) => {
              const Icon = ICONS[item.icon]
              return (
                <li key={item.to}>
                  <NavLink to={item.to}>
                    <Icon aria-hidden="true" size={18} />
                    {t(item.key)}
                  </NavLink>
                </li>
              )
            })}
          </ul>
        </nav>
        <main className="content" id="main">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
