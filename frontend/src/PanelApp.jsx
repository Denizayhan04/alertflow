import { useEffect } from 'react'
import { Navigate, Route, Routes, useNavigate } from 'react-router'
import { onUnauthorized } from './api/client'
import { AuthProvider } from './auth/AuthContext'
import { useAuth } from './auth/useAuth'
import { RequireRole } from './auth/RequireRole'
import { ROLES } from './auth/roles'
import { PanelLayout } from './components/PanelLayout'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PlaceholderPage } from './pages/PlaceholderPage'
import { ToastProvider } from './components/Toast'
import { OnCallPage } from './pages/oncall/OnCallPage'
import { ServiceDetailPage } from './pages/admin/ServiceDetailPage'
import { ServicesPage } from './pages/admin/ServicesPage'
import { TeamDetailPage } from './pages/admin/TeamDetailPage'
import { TeamsPage } from './pages/admin/TeamsPage'
import { UsersPage } from './pages/admin/UsersPage'
import { IncidentsPage } from './pages/incidents/IncidentsPage'
import { IncidentDetailPage } from './pages/incidents/IncidentDetailPage'
import { ReportPage } from './pages/incidents/ReportPage'
import { AccountPage } from './pages/AccountPage'

const { SYSTEM_ADMIN: SA, SUPERVISOR: SUP } = ROLES

function UnauthorizedRedirect() {
  const navigate = useNavigate()
  const { markLoggedOut } = useAuth()
  useEffect(() => {
    onUnauthorized(() => {
      markLoggedOut()
      navigate('/giris', { replace: true })
    })
    return () => onUnauthorized(null)
  }, [navigate, markLoggedOut])
  return null
}

/** Panel rotaları (PRD 10.1). Durum ve üstlenme sayfaları bu paketi indirmez. */
export default function PanelApp() {
  return (
    <AuthProvider>
      <ToastProvider>
      <UnauthorizedRedirect />
      <Routes>
        <Route path="/giris" element={<LoginPage />} />
        <Route
          element={
            <RequireRole roles={[]}>
              <PanelLayout />
            </RequireRole>
          }
        >
          <Route index element={<Navigate to="/olaylar" replace />} />
          <Route path="olaylar" element={<IncidentsPage />} />
          <Route path="olaylar/:number" element={<IncidentDetailPage />} />
          <Route path="olaylar/:number/rapor" element={<ReportPage />} />
          <Route path="nobet" element={<OnCallPage />} />
          <Route
            path="gecmis"
            element={
              <RequireRole roles={[SA, SUP]}>
                <PlaceholderPage titleKey="menu.history" />
              </RequireRole>
            }
          />
          {[
            ['servisler', <ServicesPage />],
            ['servisler/:id', <ServiceDetailPage />],
            ['ekipler', <TeamsPage />],
            ['ekipler/:id', <TeamDetailPage />],
            ['kullanicilar', <UsersPage />],
          ].map(([path, page]) => (
            <Route
              key={path}
              path={path}
              element={
                <RequireRole roles={[SA]}>{page}</RequireRole>
              }
            />
          ))}
          <Route path="hesabim" element={<AccountPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
      </ToastProvider>
    </AuthProvider>
  )
}
