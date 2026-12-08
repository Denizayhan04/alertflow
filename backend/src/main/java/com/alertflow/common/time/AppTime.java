package com.alertflow.common.time;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * Saat dilimi yardımcıları. Hesaplamalarda sabit +03:00 değil bölge kimliği kullanılır (PRD 4.2).
 */
public final class AppTime {

	public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

	private AppTime() {
	}

	/** API yanıtları için: ISO 8601, Europe/Istanbul farkıyla (IF-10). */
	public static OffsetDateTime toApi(Instant instant) {
		return instant == null ? null : instant.atZone(ZONE).toOffsetDateTime();
	}

}
