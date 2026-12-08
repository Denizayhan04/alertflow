package com.alertflow.admin;

/**
 * Servis oluşturulunca veya silinirken yayımlanır; dinleyiciler aynı transaction'da çalışır.
 * {@code escalation} yeni servise varsayılan kural atar (FR-4.12.6), silinen servisin kuralını siler.
 */
public record ServiceLifecycleEvent(long serviceId, Type type) {

	public enum Type {
		CREATED, DELETING
	}

}
