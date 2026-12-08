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

	@Column(name = "actor_user_id")
	private Long actorUserId;

	@Enumerated(EnumType.STRING)
	@Column(length = 20)
	private IncidentStatus stage;

	/** Kamuya açık mesaj (FR-4.5.4, FR-4.6.6); durum sayfası 1d'de bunu gösterir. */
	@Column(name = "public_message", length = 500)
	private String publicMessage;

	protected TimelineEntry() {
	}

	TimelineEntry(long incidentId, Instant occurredAt, TimelineType type, String description) {
		this.incidentId = incidentId;
		this.occurredAt = occurredAt;
		this.type = type;
		this.description = description;
	}

	TimelineEntry(long incidentId, Instant occurredAt, TimelineType type, String description, Long actorUserId,
			IncidentStatus stage, String publicMessage) {
		this(incidentId, occurredAt, type, description);
		this.actorUserId = actorUserId;
		this.stage = stage;
		this.publicMessage = publicMessage;
	}

	public long getIncidentId() {
		return this.incidentId;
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

	public IncidentStatus getStage() {
		return this.stage;
	}

	public String getPublicMessage() {
		return this.publicMessage;
	}

}
