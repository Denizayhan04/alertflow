package com.alertflow.escalation;

import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.admin.Role;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.CurrentUserIdProvider;

/** {@code /api/v1/admin/services/{id}/escalation-policy} (PRD 9). */
@RestController
@RequestMapping("/api/v1/admin/services/{serviceId}/escalation-policy")
class PolicyController {

	private final PolicyService policies;

	private final UserAccountService users;

	private final CurrentUserIdProvider currentUser;

	PolicyController(PolicyService policies, UserAccountService users, CurrentUserIdProvider currentUser) {
		this.policies = policies;
		this.users = users;
		this.currentUser = currentUser;
	}

	record LevelRequest(@NotNull(message = "{validation.required}") Integer waitMinutes, Set<Long> targetUserIds) {
	}

	record PolicyRequest(@NotNull(message = "{validation.required}") Integer finalLevelRepeatCount,
			@NotNull(message = "{validation.required}") List<@Valid @NotNull LevelRequest> levels,
			boolean confirmSingleLevel) {
	}

	record Person(long id, String name) {
	}

	record LevelResponse(int position, int waitMinutes, List<Person> targets) {
	}

	/** {@code supervisors}: Kademe 2-5 için seçilebilecek aktif Üst Seviye Yetkililer (FR-4.12.3). */
	record PolicyResponse(int finalLevelRepeatCount, List<LevelResponse> levels, List<Person> supervisors) {
	}

	@GetMapping
	PolicyResponse get(@PathVariable long serviceId) {
		return response(this.policies.get(serviceId));
	}

	@PutMapping
	PolicyResponse update(@PathVariable long serviceId, @Valid @RequestBody PolicyRequest body) {
		List<PolicyService.LevelCommand> levels = body.levels().stream().map(l -> new PolicyService.LevelCommand(l.waitMinutes(), l.targetUserIds())).toList();
		long actor = this.currentUser.currentUserId().orElseThrow();
		return response(this.policies.update(serviceId, body.finalLevelRepeatCount(), levels, body.confirmSingleLevel(), actor));
	}

	private PolicyResponse response(EscalationPolicy policy) {
		Map<Long, User> byId = this.users.findByIds(policy.getLevels()
			.stream()
			.flatMap(l -> l.getTargetUserIds().stream())
			.toList());
		List<LevelResponse> levels = policy.getLevels()
			.stream()
			.map(l -> new LevelResponse(l.getPosition(), l.getWaitMinutes(),
					l.getTargetUserIds().stream().filter(byId::containsKey).map(id -> new Person(id, byId.get(id).fullName())).toList()))
			.toList();
		List<Person> supervisors = this.users.findActiveByRole(Role.SUPERVISOR)
			.stream()
			.map(u -> new Person(u.getId(), u.fullName()))
			.toList();
		return new PolicyResponse(policy.getFinalLevelRepeatCount(), levels, supervisors);
	}

}
