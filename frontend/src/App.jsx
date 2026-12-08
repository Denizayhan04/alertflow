import { lazy, Suspense } from 'react'
import { Route, Routes } from 'react-router'
import { t } from './i18n'

// Herkese açık sayfalar ve panel ayrı lazy paketler; /durum panel kodunu indirmez (PERF-3, PRD 10.6).
const StatusPage = lazy(() => import('./pages/public/StatusPage'))
const AckPage = lazy(() => import('./pages/public/AckPage'))
const ActivationPage = lazy(() => import('./pages/public/ActivationPage'))
const PanelApp = lazy(() => import('./PanelApp'))

export function App() {
  return (
    <Suspense fallback={<p role="status">{t('common.loading')}</p>}>
      <Routes>
        <Route path="/durum/*" element={<StatusPage />} />
        <Route path="/ustlen" element={<AckPage />} />
        <Route path="/etkinlestir" element={<ActivationPage />} />
        <Route path="/*" element={<PanelApp />} />
      </Routes>
    </Suspense>
  )
}
