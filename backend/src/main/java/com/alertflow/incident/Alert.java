package com.alertflow.incident;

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

/** Ham alarm kaydı (FR-4.2.4, OR-3). */
@Entity
@Table(name = "alert")
class Alert {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "service_id", nullable = false)
	private long serviceId;

	@Column(name = "incident_id")
	private Long incidentId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AlertSource source;

	@Column(nullable = false, length = 10)
	private String status;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Severity severity;

	@Column(nullable = false, length = 200)
	private String fingerprint;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "raw_body", nullable = false)
	private String rawBody;

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	protected Alert() {
	}

	Alert(long serviceId, Long incidentId, AlertSource source, boolean firing, Severity severity, String fingerprint,
			String rawBody, Instant receivedAt) {
		this.serviceId = serviceId;
		this.incidentId = incidentId;
		this.source = source;
		this.status = firing ? "FIRING" : "RESOLVED";
		this.severity = severity;
		this.fingerprint = fingerprint;
		this.rawBody = rawBody;
		this.receivedAt = receivedAt;
	}

}
