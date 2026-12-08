package com.alertflow.incident;

import com.alertflow.admin.ServiceStatus;

/** Önem derecesi (PRD 6.2). Büyük harfli etiket sabit metindir; {@code toUpperCase()} ile üretilmez (PRD 16). */
public enum Severity {

	CRITICAL("KRİTİK", ServiceStatus.MAJOR_OUTAGE), WARNING("UYARI", ServiceStatus.DEGRADED_PERFORMANCE),
	INFO("BİLGİ", null);

	private final String upperLabel;

	private final ServiceStatus impact;

	Severity(String upperLabel, ServiceStatus impact) {
		this.upperLabel = upperLabel;
		this.impact = impact;
	}

	public String upperLabel() {
		return this.upperLabel;
	}

	/** BR-9: açılışta önemden atanan impact; INFO için null. */
	public ServiceStatus initialImpact() {
		return this.impact;
	}

}
