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
          <Route path="olaylar" element={<PlaceholderPage titleKey="menu.incidents" />} />
          <Route path="olaylar/:number" element={<PlaceholderPage titleKey="menu.incidents" />} />
          <Route path="nobet" element={<PlaceholderPage titleKey="menu.oncall" />} />
          <Route
            path="gecmis"
            element={
              <RequireRole roles={[SA, SUP]}>
                <PlaceholderPage titleKey="menu.history" />
              </RequireRole>
            }
          />
          {[
            ['servisler', 'menu.services'],
            ['servisler/:id', 'menu.services'],
            ['ekipler', 'menu.teams'],
            ['ekipler/:id', 'menu.teams'],
            ['kullanicilar', 'menu.users'],
          ].map(([path, key]) => (
            <Route
              key={path}
              path={path}
              element={
                <RequireRole roles={[SA]}>
                  <PlaceholderPage titleKey={key} />
                </RequireRole>
              }
            />
          ))}
          <Route path="hesabim" element={<PlaceholderPage titleKey="menu.account" />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </AuthProvider>
  )
}
