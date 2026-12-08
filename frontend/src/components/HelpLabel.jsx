import { useState } from 'react'
import { t } from '../i18n'

/**
 * Etiket ve yanında "?" yardım düğmesi (PRD 10). Açıklama her zaman `${htmlFor}-help` kimliğiyle DOM'da durur;
 * alan `aria-describedby` ile ona bağlanırsa ekran okuyucu okur. Düğme açıklamayı görünür yapar (UI-10: klavyeyle).
 */
export function HelpLabel({ htmlFor, label, help }) {
  const [open, setOpen] = useState(false)
  const helpId = `${htmlFor}-help`
  return (
    <>
      <span className="label-row">
        <label htmlFor={htmlFor}>{label}</label>
        <button
          type="button"
          className="help-button"
          aria-expanded={open}
          aria-controls={helpId}
          aria-label={t('help.button', { label })}
          onClick={() => setOpen((o) => !o)}
        >
          ?
        </button>
      </span>
      <span id={helpId} className="help-text" hidden={!open}>
        {help}
      </span>
    </>
  )
}
