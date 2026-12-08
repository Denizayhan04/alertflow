import { formatDateTime } from '../../utils/format'
import { t } from '../../i18n'

/** "Bu değişiklikten sonra 12.01.2027 09:00 - 19.01.2027 09:00 aralığında nöbetçi yok" (4.11-A4). */
export function gapText(gap) {
  return t('oncall.gap', { from: formatDateTime(gap.startsAt), to: formatDateTime(gap.endsAt) })
}
