package com.alertflow.escalation;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.ServiceLifecycleEvent;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserCleanup;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.Messages;

/** Yükseltme Kuralı Tanımla (UC-10, PRD 7.12, BR-4, BR-5). */
@Service
public class PolicyService implements UserCleanup {

	static final int DEFAULT_WAIT = 5;

	static final int DEFAULT_REPEAT = 3;

	private final EscalationPolicyRepository policies;

	private final UserAccountService users;

	private final ServiceAdminService services;

	private final AuditService audit;

	private final Messages messages;

	private final Clock clock;

	PolicyService(EscalationPolicyRepository policies, UserAccountService users, ServiceAdminService services,
			AuditService audit, Messages messages, Clock clock) {
		this.policies = policies;
		this.users = users;
		this.services = services;
		this.audit = audit;
		this.messages = messages;
		this.clock = clock;
	}

	public record LevelCommand(int waitMinutes, Set<Long> targetUserIds) {
	}

	/**
	 * FR-4.12.6, D11: Kademe 1 nöbetçi 5 dk; Kademe 2 o an aktif tüm SUPERVISOR'lar 5 dk; tekrar 3. SUPERVISOR yoksa
	 * yalnızca Kademe 1.
	 */
	@EventListener
	void onServiceLifecycle(ServiceLifecycleEvent event) {
		if (event.type() == ServiceLifecycleEvent.Type.DELETING) {
			this.policies.findByServiceId(event.serviceId()).ifPresent(this.policies::delete);
			return;
		}
		EscalationPolicy policy = new EscalationPolicy(event.serviceId(), DEFAULT_REPEAT, this.clock.instant());
		policy.levels().add(new EscalationLevel(policy, 1, DEFAULT_WAIT, Set.of()));
		Set<Long> supervisors = this.users.findActiveByRole(Role.SUPERVISOR)
			.stream()
			.map(User::getId)
			.collect(Collectors.toCollection(LinkedHashSet::new));
		if (!supervisors.isEmpty()) {
			policy.levels().add(new EscalationLevel(policy, 2, DEFAULT_WAIT, supervisors));
		}
		this.policies.save(policy);
	}

	@Transactional(readOnly = true)
	public EscalationPolicy get(long serviceId) {
		this.services.get(serviceId);
		return this.policies.findByServiceId(serviceId).orElseThrow(ApiException::notFound);
	}

	/** FR-4.12.1-5, FR-4.12.7, FR-4.12.8. Kademeler baştan yazılır; açık olaylar kopyayı kullanır (BR-5). */
	@Transactional
	public EscalationPolicy update(long serviceId, int finalLevelRepeatCount, List<LevelCommand> levels,
			boolean confirmSingleLevel, long actorId) {
		EscalationPolicy policy = get(serviceId);
		validate(finalLevelRepeatCount, levels);
		if (levels.size() == 1 && !confirmSingleLevel) {
			throw ApiException.conflict("policy.singleLevel", Map.of("singleLevel", true));
		}
		policy.levels().clear();
		this.policies.saveAndFlush(policy);
		for (int i = 0; i < levels.size(); i++) {
			LevelCommand level = levels.get(i);
			Set<Long> targets = (i == 0) ? Set.of() : level.targetUserIds();
			policy.levels().add(new EscalationLevel(policy, i + 1, level.waitMinutes(), targets));
		}
		policy.setFinalLevelRepeatCount(finalLevelRepeatCount, this.clock.instant());
		this.audit.record(AuditAction.POLICY_CHANGED, actorId, null, "SERVICE", String.valueOf(serviceId), null);
		return this.policies.save(policy);
	}

	private void validate(int repeat, List<LevelCommand> levels) {
		if (levels == null || levels.isEmpty() || levels.size() > 5) {
			throw ApiException.field("levels", "policy.levelCount");
		}
		if (repeat < 0 || repeat > 5) {
			throw ApiException.field("finalLevelRepeatCount", "policy.repeatCount");
		}
		Set<Long> supervisors = this.users.findActiveByRole(Role.SUPERVISOR)
			.stream()
			.map(User::getId)
			.collect(Collectors.toSet());
		for (int i = 0; i < levels.size(); i++) {
			LevelCommand level = levels.get(i);
			String field = "levels[" + i + "]";
			if (level.waitMinutes() < 1 || level.waitMinutes() > 60) {
				throw ApiException.field(field + ".waitMinutes", "policy.waitMinutes");
			}
			if (i == 0) {
				continue;
			}
			Set<Long> targets = level.targetUserIds() == null ? Set.of() : level.targetUserIds();
			if (targets.isEmpty()) {
				throw ApiException.field(field + ".targetUserIds", this.messages.get("policy.targetsRequired", i + 1));
			}
			if (!supervisors.containsAll(targets)) {
				throw ApiException.field(field + ".targetUserIds", this.messages.get("policy.targetsSupervisor", i + 1));
			}
		}
	}

	@Override
	public List<String> describeImpact(User user) {
		List<String> lines = new ArrayList<>();
		for (EscalationPolicy policy : this.policies.findByTargetUser(user.getId())) {
			String serviceName = this.services.get(policy.getServiceId()).getName();
			for (EscalationLevel level : policy.getLevels()) {
				if (level.getTargetUserIds().contains(user.getId())) {
					String key = level.getTargetUserIds().size() == 1 ? "impact.levelEmpty" : "impact.level";
					lines.add(this.messages.get(key, serviceName, level.getPosition()));
				}
			}
		}
		return lines;
	}

	/** FR-4.14.5: kapatılan veya SUPERVISOR rolü kaldırılan kullanıcı kademe hedeflerinden çıkar. */
	@Override
	public void removeUser(long userId, Reason reason) {
		if (reason == Reason.ON_CALL_ROLE_REMOVED) {
			return;
		}
		for (EscalationPolicy policy : this.policies.findByTargetUser(userId)) {
			policy.levels().forEach(level -> level.removeTarget(userId));
		}
	}

}
