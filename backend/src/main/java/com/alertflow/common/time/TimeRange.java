package com.alertflow.common.time;

import java.time.OffsetDateTime;

/** API'de dönen zaman aralığı, Europe/Istanbul farkıyla (IF-10). Nöbet boşlukları için kullanılır. */
public record TimeRange(OffsetDateTime startsAt, OffsetDateTime endsAt) {

}
