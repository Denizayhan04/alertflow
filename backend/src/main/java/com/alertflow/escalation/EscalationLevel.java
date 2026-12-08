package com.alertflow.escalation;

import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Kademe (EA: YukseltmeKademesi). Kademe 1'in hedefi her zaman ekip nöbetçisidir; hedef satırı olmaz. */
@Entity
@Table(name = "escalation_level")
public class EscalationLevel {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "policy_id")
	private EscalationPolicy policy;

	@Column(nullable = false)
	private int position;

	@Column(name = "wait_minutes", nullable = false)
	private int waitMinutes;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "escalation_level_target", joinColumns = @JoinColumn(name = "level_id"))
	@Column(name = "user_id", nullable = false)
	private Set<Long> targetUserIds = new LinkedHashSet<>();

	protected EscalationLevel() {
	}

	EscalationLevel(EscalationPolicy policy, int position, int waitMinutes, Set<Long> targetUserIds) {
		this.policy = policy;
		this.position = position;
		this.waitMinutes = waitMinutes;
		this.targetUserIds.addAll(targetUserIds);
	}

	boolean removeTarget(long userId) {
		return this.targetUserIds.remove(userId);
	}

	public int getPosition() {
		return this.position;
	}

	public int getWaitMinutes() {
		return this.waitMinutes;
	}

	public Set<Long> getTargetUserIds() {
		return Set.copyOf(this.targetUserIds);
	}

	EscalationPolicy getPolicy() {
		return this.policy;
	}

}
