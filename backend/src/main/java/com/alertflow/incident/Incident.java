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

import com.alertflow.admin.ServiceStatus;

/** Olay (EA: Olay). Durum geçişleri PRD 6.1; yükseltme alanları 6.5. */
@Entity
@Table(name = "incident")
public class Incident {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, updatable = false)
	private long number;

	@Column(name = "service_id", nullable = false, updatable = false)
	private long serviceId;

	@Column(nullable = false, length = 200)
	private String title;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Severity severity;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private IncidentStatus status = IncidentStatus.TRIGGERED;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private ServiceStatus impact;

	@Column(nullable = false, length = 200)
	private String fingerprint;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AlertSource source;

	@Column(name = "alert_count", nullable = false)
	private int alertCount = 1;

	@Column(name = "current_level")
	private Integer currentLevel;

	@Column(name = "escalation_stopped", nullable = false)
	private boolean escalationStopped;

	@Column(nullable = false)
	private boolean unanswered;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "policy_snapshot")
	private String policySnapshot;

	@Column(name = "opened_at", nullable = false, updatable = false)
	private Instant openedAt;

	@Column(name = "report_reminder_sent", nullable = false)
	private boolean reportReminderSent;

	@Column(name = "source_resolved_at")
	private Instant sourceResolvedAt;

	@Column(name = "acknowledged_at")
	private Instant acknowledgedAt;

	@Column(name = "acknowledged_by")
	private Long acknowledgedBy;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	@Column(name = "resolved_by")
	private Long resolvedBy;

	@Column(name = "resolution_note", length = 2000)
	private String resolutionNote;

	protected Incident() {
	}

	Incident(long number, long serviceId, String title, Severity severity, String fingerprint, AlertSource source,
			Instant openedAt) {
		this.number = number;
		this.serviceId = serviceId;
		this.title = title;
		this.severity = severity;
		this.impact = severity.initialImpact();
		this.fingerprint = fingerprint;
		this.source = source;
		this.openedAt = openedAt;
	}

	void repeated() {
		this.alertCount++;
	}

	/** FR-4.2.10: kaynak çözüldü; olay üstlenilmemişse yükseltme durur. Döner: yükseltme durduruldu mu. */
	boolean sourceResolved(Instant at) {
		this.sourceResolvedAt = at;
		if (this.status == IncidentStatus.TRIGGERED && !this.escalationStopped) {
			this.escalationStopped = true;
			return true;
		}
		return false;
	}

	void setPolicySnapshot(String json) {
		this.policySnapshot = json;
	}

	void setCurrentLevel(int level) {
		this.currentLevel = level;
	}

	void markUnanswered() {
		this.unanswered = true;
	}

	/** FR-4.5.1, FR-4.5.6: aşama ve etki güncellemesi; durum kontrolü çağıranda. */
	void update(IncidentStatus stage, ServiceStatus impact) {
		this.status = stage;
		if (impact != null) {
			this.impact = impact;
		}
	}

	/** FR-4.6.1-4: kapatma; durum kontrolü çağıranda. */
	void resolve(long userId, String note, Instant at) {
		this.status = IncidentStatus.RESOLVED;
		this.resolvedBy = userId;
		this.resolutionNote = note;
		this.resolvedAt = at;
	}

	/** Üstlenilmiş ve henüz kapatılmamış: güncellenebilir ve kapatılabilir (PRD 6.1). */
	public boolean isInProgress() {
		return this.status != IncidentStatus.TRIGGERED && this.status != IncidentStatus.RESOLVED;
	}

	/** Yükseltme işi çalışmalı mı (PRD 6.5). */
	public boolean isEscalating() {
		return this.status == IncidentStatus.TRIGGERED && !this.escalationStopped;
	}

	public String displayNumber() {
		return "OLY-" + this.number;
	}

	public Long getId() {
		return this.id;
	}

	public long getNumber() {
		return this.number;
	}

	public long getServiceId() {
		return this.serviceId;
	}

	public String getTitle() {
		return this.title;
	}

	public Severity getSeverity() {
		return this.severity;
	}

	public IncidentStatus getStatus() {
		return this.status;
	}

	public ServiceStatus getImpact() {
		return this.impact;
	}

	public String getFingerprint() {
		return this.fingerprint;
	}

	public int getAlertCount() {
		return this.alertCount;
	}

	public Integer getCurrentLevel() {
		return this.currentLevel;
	}

	public boolean isEscalationStopped() {
		return this.escalationStopped;
	}

	public boolean isUnanswered() {
		return this.unanswered;
	}

	public String getPolicySnapshot() {
		return this.policySnapshot;
	}

	public Instant getOpenedAt() {
		return this.openedAt;
	}

	public AlertSource getSource() {
		return this.source;
	}

	public Instant getAcknowledgedAt() {
		return this.acknowledgedAt;
	}

	public Long getAcknowledgedBy() {
		return this.acknowledgedBy;
	}

	public Instant getResolvedAt() {
		return this.resolvedAt;
	}

	public String getResolutionNote() {
		return this.resolutionNote;
	}

}
