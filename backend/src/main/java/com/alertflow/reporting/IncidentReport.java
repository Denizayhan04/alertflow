package com.alertflow.reporting;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/** Olay raporu (PRD 5.1, 7.7). */
@Entity
@Table(name = "incident_report")
class IncidentReport {

	enum Status {

		DRAFT, PUBLISHED

	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "incident_id", nullable = false, updatable = false)
	private long incidentId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Status status;

	private String summary;

	@Column(name = "root_cause")
	private String rootCause;

	private String impact;

	@Column(name = "created_by")
	private Long createdBy;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	@Column(name = "published_by")
	private Long publishedBy;

	@OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
	@JoinColumn(name = "report_id", nullable = false)
	@OrderBy("position")
	private List<ReportAction> actions = new ArrayList<>();

	protected IncidentReport() {
	}

	IncidentReport(long incidentId, long createdBy, Instant now) {
		this.incidentId = incidentId;
		this.status = Status.DRAFT;
		this.createdBy = createdBy;
		this.createdAt = now;
		this.updatedAt = now;
	}

	void update(String summary, String rootCause, String impact, List<ReportAction> actions, Instant now) {
		this.summary = summary;
		this.rootCause = rootCause;
		this.impact = impact;
		this.actions.clear();
		this.actions.addAll(actions);
		this.updatedAt = now;
	}

	void publish(long userId, Instant now) {
		this.status = Status.PUBLISHED;
		this.publishedBy = userId;
		this.publishedAt = now;
		this.updatedAt = now;
	}

	boolean isPublished() {
		return this.status == Status.PUBLISHED;
	}

	long getIncidentId() {
		return this.incidentId;
	}

	Status getStatus() {
		return this.status;
	}

	String getSummary() {
		return this.summary;
	}

	String getRootCause() {
		return this.rootCause;
	}

	String getImpact() {
		return this.impact;
	}

	List<ReportAction> getActions() {
		return this.actions;
	}

	Instant getPublishedAt() {
		return this.publishedAt;
	}

	Long getPublishedBy() {
		return this.publishedBy;
	}

}
