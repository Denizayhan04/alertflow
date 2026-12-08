import { t } from '../../i18n'
import { CopyButton } from './CopyButton'

/** Yeni anahtar yalnızca bir kez gösterilir (FR-4.13.3, 4.13-A2). */
export function KeyNotice({ service, onClose }) {
  return (
    <div className="alert alert-warning stack" role="alert">
      <p>
        <strong>{t('services.keyOnce', { name: service.name })}</strong>
      </p>
      <p className="code">{service.key}</p>
      <div className="actions">
        <CopyButton text={service.key} />
        <button type="button" className="button" onClick={onClose}>
          {t('services.keySaved')}
        </button>
      </div>
    </div>
  )
}
