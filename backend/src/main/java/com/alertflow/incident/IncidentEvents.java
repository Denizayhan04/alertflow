package com.alertflow.incident;

/** incident paketinin yayımladığı olaylar; aynı transaction içinde dinlenir (PRD 4.1). */
public final class IncidentEvents {

	private IncidentEvents() {
	}

	/** Önemi INFO olmayan yeni olay açıldı: yükseltme başlatılmalı (PRD 6.5). */
	public record Opened(long incidentId) {
	}

	/** Yükseltme durduruldu: olayın bekleyen işleri silinmeli (FR-4.2.10). */
	public record EscalationStopped(long incidentId) {
	}

}
