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

/** Zaman çizelgesi kaydı (PRD 6.6). Açıklama iç metindir, durum sayfasında gösterilmez. */
@Entity
@Table(name = "timeline_entry")
public class TimelineEntry {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "incident_id", nullable = false)
	private long incidentId;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private TimelineType type;

	@Column(nullable = false, length = 2000)
	private String description;

	protected TimelineEntry() {
	}

	TimelineEntry(long incidentId, Instant occurredAt, TimelineType type, String description) {
		this.incidentId = incidentId;
		this.occurredAt = occurredAt;
		this.type = type;
		this.description = description;
	}

	public TimelineType getType() {
		return this.type;
	}

	public String getDescription() {
		return this.description;
	}

	public Instant getOccurredAt() {
		return this.occurredAt;
	}

}
