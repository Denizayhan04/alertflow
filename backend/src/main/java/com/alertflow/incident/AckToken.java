package com.alertflow.incident;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Üstlenme anahtarı satırı (PRD 6.7). Doğrulama ve kullanım 1c'de. */
@Entity
@Table(name = "ack_token")
class AckToken {

	@Id
	private UUID id;

	@Column(name = "incident_id", nullable = false)
	private long incidentId;

	@Column(name = "user_id", nullable = false)
	private long userId;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	protected AckToken() {
	}

	AckToken(UUID id, long incidentId, long userId, Instant expiresAt) {
		this.id = id;
		this.incidentId = incidentId;
		this.userId = userId;
		this.expiresAt = expiresAt;
	}

}
