package com.alertflow.admin;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.CurrentUserIdProvider;

/** {@code /api/v1/admin/teams} (PRD 9). */
@RestController
@RequestMapping("/api/v1/admin/teams")
class TeamAdminController {

	private final TeamService teams;

	private final ServiceAdminService services;

	private final CurrentUserIdProvider currentUser;

	TeamAdminController(TeamService teams, ServiceAdminService services, CurrentUserIdProvider currentUser) {
		this.teams = teams;
		this.services = services;
		this.currentUser = currentUser;
	}

	record TeamRequest(@NotBlank(message = "{validation.required}") @Size(min = 2, max = 50, message = "{team.nameLength}") String name) {
	}

	record MembersRequest(@NotNull Set<Long> userIds, boolean confirmGaps) {
	}

	record Member(long id, String name, List<Role> roles, boolean active) {

		static Member from(User u) {
			return new Member(u.getId(), u.fullName(), u.getRoles().stream().sorted().toList(), u.isActive());
		}
	}

	record ServiceRef(long id, String name, boolean active) {
	}

	record TeamDetail(long id, String name, List<Member> members, List<ServiceRef> services) {
	}

	@GetMapping("/{id}")
	TeamDetail get(@PathVariable long id) {
		return detail(this.teams.get(id));
	}

	@PostMapping
	TeamDetail create(@Valid @RequestBody TeamRequest body) {
		return detail(this.teams.create(body.name(), actor()));
	}

	@PatchMapping("/{id}")
	TeamDetail rename(@PathVariable long id, @Valid @RequestBody TeamRequest body) {
		return detail(this.teams.rename(id, body.name(), actor()));
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable long id) {
		this.teams.delete(id, actor());
		return ResponseEntity.noContent().build();
	}

	@PutMapping("/{id}/members")
	TeamDetail setMembers(@PathVariable long id, @Valid @RequestBody MembersRequest body) {
		return detail(this.teams.setMembers(id, body.userIds(), body.confirmGaps(), actor()));
	}

	private TeamDetail detail(Team team) {
		List<Member> members = team.getMembers().stream()
			.sorted(Comparator.comparing(User::fullName))
			.map(Member::from)
			.toList();
		List<ServiceRef> services = this.services.listByTeam(team.getId())
			.stream()
			.map(s -> new ServiceRef(s.getId(), s.getName(), s.isActive()))
			.toList();
		return new TeamDetail(team.getId(), team.getName(), members, services);
	}

	private long actor() {
		return this.currentUser.currentUserId().orElseThrow();
	}

}
