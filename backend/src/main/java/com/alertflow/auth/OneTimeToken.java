package com.alertflow.auth;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Tek kullanımlık bağlantı (PRD 6.8). Veritabanında yalnızca SHA-256 özeti tutulur. */
@Entity
@Table(name = "one_time_token")
class OneTimeToken {

	enum Purpose {
		ACTIVATION, PASSWORD_RESET
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Purpose purpose;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "token_hash", nullable = false, length = 64)
	private String tokenHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected OneTimeToken() {
	}

	OneTimeToken(long userId, Purpose purpose, String tokenHash, Instant expiresAt, Instant createdAt) {
		this.userId = userId;
		this.purpose = purpose;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
		this.createdAt = createdAt;
	}

	boolean isUsableAt(Instant now) {
		return this.usedAt == null && this.expiresAt.isAfter(now);
	}

	void markUsed(Instant now) {
		this.usedAt = now;
	}

	Long getUserId() {
		return this.userId;
	}

}
