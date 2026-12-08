package com.alertflow.oncall;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Nöbet takası (EA: NobetTakasi). Takas rotasyondan önceliklidir (FR-4.11.4). */
@Entity
@Table(name = "shift_swap")
class ShiftSwap {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "team_id", nullable = false)
	private Long teamId;

	@Column(name = "starts_at", nullable = false)
	private Instant startsAt;

	@Column(name = "ends_at", nullable = false)
	private Instant endsAt;

	@Column(name = "replacement_user_id")
	private Long replacementUserId;

	@Column(name = "created_by")
	private Long createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected ShiftSwap() {
	}

	ShiftSwap(long teamId, Instant startsAt, Instant endsAt, long replacementUserId, Long createdBy, Instant createdAt) {
		this.teamId = teamId;
		this.startsAt = startsAt;
		this.endsAt = endsAt;
		this.replacementUserId = replacementUserId;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	OnCallCalculator.SwapSpec spec() {
		return new OnCallCalculator.SwapSpec(this.startsAt, this.endsAt, this.replacementUserId);
	}

	boolean overlaps(Instant start, Instant end) {
		return this.startsAt.isBefore(end) && this.endsAt.isAfter(start);
	}

	Long getId() {
		return this.id;
	}

	Long getTeamId() {
		return this.teamId;
	}

	Instant getStartsAt() {
		return this.startsAt;
	}

	Instant getEndsAt() {
		return this.endsAt;
	}

	Long getReplacementUserId() {
		return this.replacementUserId;
	}

}
