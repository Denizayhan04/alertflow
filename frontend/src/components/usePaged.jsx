import { useState } from 'react'
import { t } from '../i18n'

/** İstemci tarafı sayfalama, sayfa başına 25 satır (UI-12). */
export function usePaged(rows, size = 25) {
  const [page, setPage] = useState(0)
  const pages = Math.max(1, Math.ceil(rows.length / size))
  const current = Math.min(page, pages - 1)
  return {
    rows: rows.slice(current * size, current * size + size),
    pager:
      pages > 1 ? (
        <nav className="pager" aria-label={t('common.pages')}>
          <button type="button" className="button" disabled={current === 0} onClick={() => setPage(current - 1)}>
            {t('common.prev')}
          </button>
          <span>{t('common.pageOf', { page: current + 1, pages })}</span>
          <button type="button" className="button" disabled={current >= pages - 1} onClick={() => setPage(current + 1)}>
            {t('common.next')}
          </button>
        </nav>
      ) : null,
  }
}
