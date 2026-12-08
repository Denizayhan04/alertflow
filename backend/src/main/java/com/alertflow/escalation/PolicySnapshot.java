package com.alertflow.escalation;

import java.util.List;

/** Olay açıldığı andaki kuralın kopyası (FR-4.3.11, BR-5); {@code incident.policy_snapshot} JSON'u. */
record PolicySnapshot(int finalLevelRepeatCount, List<Level> levels) {

	record Level(int position, int waitMinutes, List<Long> targetUserIds) {
	}

	static PolicySnapshot of(EscalationPolicy policy) {
		return new PolicySnapshot(policy.getFinalLevelRepeatCount(), policy.getLevels()
			.stream()
			.map(l -> new Level(l.getPosition(), l.getWaitMinutes(), l.getTargetUserIds().stream().sorted().toList()))
			.toList());
	}

	Level level(int position) {
		return this.levels.get(position - 1);
	}

}
