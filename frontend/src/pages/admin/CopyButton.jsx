import { useState } from 'react'
import { t } from '../../i18n'

export function CopyButton({ text }) {
  const [copied, setCopied] = useState(false)
  return (
    <button
      type="button"
      className="button"
      onClick={async () => {
        await navigator.clipboard?.writeText(text)
        setCopied(true)
      }}
    >
      {copied ? t('common.copied') : t('common.copy')}
    </button>
  )
}
