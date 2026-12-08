package com.alertflow.incident;

/** incident paketinin yayımladığı olaylar (PRD 4.1). */
public final class IncidentEvents {

	private IncidentEvents() {
	}

	/** Önemi INFO olmayan yeni olay açıldı: yükseltme başlatılmalı (PRD 6.5). Aynı transaction'da dinlenir. */
	public record Opened(long incidentId) {
	}

	/**
	 * Yükseltme durdu: kaynak çözüldü, olay üstlenildi ya da kapatıldı; bekleyen işler silinmeli (FR-4.2.10, FR-4.4.6,
	 * FR-4.6.7). Aynı transaction'da dinlenir.
	 */
	public record EscalationStopped(long incidentId) {
	}

	/**
	 * Olay üstlendi (FR-4.4.7). Commit sonrasında dinlenir: Telegram mesajları güncellenir, diğer alıcılara bilgi gider.
	 * {@code via}: PANEL, EMAIL veya TELEGRAM.
	 */
	public record Acknowledged(long incidentId, long userId, String via) {
	}

	/**
	 * Kamuya açık mesaj yayımlandı: durum güncellemesi veya kapanış mesajı (FR-4.5.8, FR-4.6.6). Commit sonrasında
	 * abonelere e-posta gider. İç not ve kişi adı taşımaz (BR-10).
	 */
	public record PublicMessagePublished(long serviceId, IncidentStatus stage, String message, java.time.Instant at) {
	}

}
