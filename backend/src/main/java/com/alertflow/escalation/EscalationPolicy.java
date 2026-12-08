package com.alertflow.escalation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/** Servisin yükseltme kuralı (EA: YukseltmeKurali), BR-4. */
@Entity
@Table(name = "escalation_policy")
public class EscalationPolicy {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "service_id", nullable = false, unique = true)
	private Long serviceId;

	@Column(name = "final_level_repeat_count", nullable = false)
	private int finalLevelRepeatCount;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@OneToMany(mappedBy = "policy", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
	@OrderBy("position")
	private List<EscalationLevel> levels = new ArrayList<>();

	protected EscalationPolicy() {
	}

	EscalationPolicy(long serviceId, int finalLevelRepeatCount, Instant updatedAt) {
		this.serviceId = serviceId;
		this.finalLevelRepeatCount = finalLevelRepeatCount;
		this.updatedAt = updatedAt;
	}

	void setFinalLevelRepeatCount(int count, Instant now) {
		this.finalLevelRepeatCount = count;
		this.updatedAt = now;
	}

	List<EscalationLevel> levels() {
		return this.levels;
	}

	public Long getId() {
		return this.id;
	}

	public Long getServiceId() {
		return this.serviceId;
	}

	public int getFinalLevelRepeatCount() {
		return this.finalLevelRepeatCount;
	}

	public List<EscalationLevel> getLevels() {
		return List.copyOf(this.levels);
	}

}
