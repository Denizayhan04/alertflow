import { useEffect, useRef } from 'react'
import { t } from '../i18n'

/** Onay penceresi (UI-7). `children` açıklama; Esc ve İptal kapatır. */
export function ConfirmDialog({ title, children, confirmLabel, danger = false, onConfirm, onCancel, busy = false }) {
  const ref = useRef(null)
  useEffect(() => {
    const dialog = ref.current
    if (!dialog || dialog.open) return
    // jsdom showModal desteklemez; orada yalnızca açık işaretlenir.
    if (dialog.showModal) dialog.showModal()
    else dialog.setAttribute('open', '')
  }, [])
  return (
    <dialog ref={ref} className="dialog" aria-labelledby="dialog-title" onCancel={(e) => {
      e.preventDefault()
      onCancel()
    }}>
      <h2 id="dialog-title">{title}</h2>
      <div className="dialog-body">{children}</div>
      <div className="actions">
        <button type="button" className="button" onClick={onCancel} disabled={busy}>
          {t('common.cancel')}
        </button>
        <button
          type="button"
          className={`button ${danger ? 'button-danger' : 'button-primary'}`}
          onClick={onConfirm}
          disabled={busy}
        >
          {confirmLabel ?? t('common.confirm')}
        </button>
      </div>
    </dialog>
  )
}

/** Hata kutusu: genel mesaj ve alan mesajları (UI-4, UI-5). */
export function ErrorBox({ error }) {
  if (!error) return null
  const fields = Object.values(error.fields ?? {})
  return (
    <div className="alert alert-error" role="alert">
      {fields.length === 0 ? <p>{error.message}</p> : fields.map((m) => <p key={m}>{m}</p>)}
    </div>
  )
}

export function FieldError({ error, name }) {
  const message = error?.fields?.[name]
  return message ? <p className="field-error">{message}</p> : null
}

/** Form penceresi: içerik ve düğmeler `children` içinde; Esc `onClose` çağırır. */
export function Dialog({ title, children, onClose }) {
  const ref = useRef(null)
  useEffect(() => {
    const dialog = ref.current
    if (!dialog || dialog.open) return
    if (dialog.showModal) dialog.showModal()
    else dialog.setAttribute('open', '')
  }, [])
  return (
    <dialog ref={ref} className="dialog" aria-labelledby="form-dialog-title" onCancel={(e) => {
      e.preventDefault()
      onClose()
    }}>
      <h2 id="form-dialog-title">{title}</h2>
      {children}
    </dialog>
  )
}
