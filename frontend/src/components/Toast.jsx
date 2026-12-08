import { useCallback, useState } from 'react'
import { ToastContext } from './toastContext'

/** Kısa başarı bildirimi (UI-6): 4 saniye sonra kaybolur. */
export function ToastProvider({ children }) {
  const [message, setMessage] = useState(null)
  const show = useCallback((text) => {
    setMessage(text)
    setTimeout(() => setMessage((current) => (current === text ? null : current)), 4000)
  }, [])
  return (
    <ToastContext.Provider value={show}>
      {children}
      {message && (
        <div className="toast" role="status">
          {message}
        </div>
      )}
    </ToastContext.Provider>
  )
}
