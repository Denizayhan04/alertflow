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

	private static final java.time.format.DateTimeFormatter DISPLAY = java.time.format.DateTimeFormatter
		.ofPattern("dd.MM.yyyy HH:mm");

	/** E-posta ve Telegram metinleri için: dd.MM.yyyy HH:mm, Europe/Istanbul (UI-11, OR-9). */
	public static String display(Instant instant) {
		return instant == null ? "" : DISPLAY.format(instant.atZone(ZONE));
	}

	private static final java.time.format.DateTimeFormatter CLOCK = java.time.format.DateTimeFormatter.ofPattern("HH:mm");

	/** Mesajlardaki saat: HH:mm, Europe/Istanbul ("OLY-142 üstlenildi (03:15)"). */
	public static String clock(Instant instant) {
		return instant == null ? "" : CLOCK.format(instant.atZone(ZONE));
	}

	/** Formdan gelen yerel (Europe/Istanbul) tarih-saat. */
	public static Instant fromLocal(java.time.LocalDateTime local) {
		return local == null ? null : local.atZone(ZONE).toInstant();
	}

	/** API yanıtları için: ISO 8601, Europe/Istanbul farkıyla (IF-10). */
	public static OffsetDateTime toApi(Instant instant) {
		return instant == null ? null : instant.atZone(ZONE).toOffsetDateTime();
	}

}
