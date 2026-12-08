package com.alertflow.common.audit;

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

/**
 * Denetim izi kaydı (SEC-9). Yalnızca eklenir; uygulama arayüzünden değiştirilmez, silinmez.
 */
@Entity
@Table(name = "audit_log")
public class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "occurred_at", nullable = false, updatable = false)
	private Instant occurredAt;

	@Column(name = "user_id", updatable = false)
	private Long userId;

	@Column(length = 45, updatable = false)
	private String ip;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 50, updatable = false)
	private AuditAction action;

	@Column(name = "target_type", length = 30, updatable = false)
	private String targetType;

	@Column(name = "target_id", length = 50, updatable = false)
	private String targetId;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(updatable = false)
	private String details;

	protected AuditLog() {
	}

	AuditLog(Instant occurredAt, Long userId, String ip, AuditAction action, String targetType, String targetId,
			String details) {
		this.occurredAt = occurredAt;
		this.userId = userId;
		this.ip = ip;
		this.action = action;
		this.targetType = targetType;
		this.targetId = targetId;
		this.details = details;
	}

	public Long getId() {
		return this.id;
	}

	public Instant getOccurredAt() {
		return this.occurredAt;
	}

	public Long getUserId() {
		return this.userId;
	}

	public String getIp() {
		return this.ip;
	}

	public AuditAction getAction() {
		return this.action;
	}

	public String getTargetType() {
		return this.targetType;
	}

	public String getTargetId() {
		return this.targetId;
	}

	public String getDetails() {
		return this.details;
	}

}
