package com.alertflow.oncall;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Haftalık rotasyonun bir sürümü (EA: Rotasyon, D3). Sürümler değiştirilmez; düzenlemede eski sürüm kapatılır,
 * yeni sürüm eklenir. Böylece geçmiş nöbet kayıtları değişmez (FR-4.11.9).
 */
@Entity
@Table(name = "rotation_version")
class RotationVersion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "team_id", nullable = false)
	private Long teamId;

	/** ISO: 1 = Pazartesi. */
	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "handover_day", nullable = false)
	private int handoverDay;

	@Column(name = "handover_time", nullable = false)
	private LocalTime handoverTime;

	@Column(name = "start_date", nullable = false)
	private LocalDate startDate;

	@Column(name = "effective_from", nullable = false)
	private Instant effectiveFrom;

	@Column(name = "effective_to")
	private Instant effectiveTo;

	@Column(name = "created_by")
	private Long createdBy;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "rotation_member", joinColumns = @JoinColumn(name = "rotation_version_id"))
	@OrderColumn(name = "position")
	@Column(name = "user_id")
	private List<Long> memberUserIds = new ArrayList<>();

	protected RotationVersion() {
	}

	RotationVersion(long teamId, int handoverDay, LocalTime handoverTime, LocalDate startDate, Instant effectiveFrom,
			List<Long> memberUserIds, Long createdBy) {
		this.teamId = teamId;
		this.handoverDay = handoverDay;
		this.handoverTime = handoverTime;
		this.startDate = startDate;
		this.effectiveFrom = effectiveFrom;
		this.memberUserIds.addAll(memberUserIds);
		this.createdBy = createdBy;
	}

	/** Aynı devir ayarlarıyla, verilen üyelerle yeni sürüm. */
	RotationVersion successor(Instant from, List<Long> members, Long createdBy) {
		return new RotationVersion(this.teamId, this.handoverDay, this.handoverTime, this.startDate, from, members,
				createdBy);
	}

	void close(Instant at) {
		this.effectiveTo = at;
	}

	OnCallCalculator.RotationSpec spec() {
		return new OnCallCalculator.RotationSpec(this.effectiveFrom, this.effectiveTo, this.startDate, this.handoverTime,
				List.copyOf(this.memberUserIds));
	}

	Long getId() {
		return this.id;
	}

	Long getTeamId() {
		return this.teamId;
	}

	int getHandoverDay() {
		return this.handoverDay;
	}

	LocalTime getHandoverTime() {
		return this.handoverTime;
	}

	LocalDate getStartDate() {
		return this.startDate;
	}

	Instant getEffectiveTo() {
		return this.effectiveTo;
	}

	List<Long> getMemberUserIds() {
		return List.copyOf(this.memberUserIds);
	}

}
