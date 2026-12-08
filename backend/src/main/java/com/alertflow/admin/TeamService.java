package com.alertflow.admin;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.time.TimeRange;

/** Ekipleri Yönet (UC-13, PRD 7.15). */
@Service
public class TeamService {

	private final TeamRepository teams;

	private final UserRepository users;

	private final MonitoredServiceRepository services;

	/** Tembel: OnCallService de TeamService kullandığı için bean döngüsü olmasın. */
	private final ObjectProvider<TeamMembershipCleanup> membershipCleanups;

	private final AuditService audit;

	private final Clock clock;

	TeamService(TeamRepository teams, UserRepository users, MonitoredServiceRepository services,
			ObjectProvider<TeamMembershipCleanup> membershipCleanups, AuditService audit, Clock clock) {
		this.teams = teams;
		this.users = users;
		this.services = services;
		this.membershipCleanups = membershipCleanups;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<Team> list() {
		return this.teams.findAllByOrderByNameAsc();
	}

	@Transactional(readOnly = true)
	public Team get(long id) {
		return this.teams.findById(id).orElseThrow(ApiException::notFound);
	}

	@Transactional(readOnly = true)
	public long serviceCount(long teamId) {
		return this.services.countByTeamId(teamId);
	}

	/** FR-4.15.1 */
	@Transactional
	public Team create(String name, long actorId) {
		String trimmed = name.trim();
		if (this.teams.existsByNameIgnoreCase(trimmed)) {
			throw ApiException.field("name", "team.nameTaken");
		}
		Team team = this.teams.save(new Team(trimmed, this.clock.instant()));
		this.audit.record(AuditAction.TEAM_CHANGED, actorId, null, "TEAM", team.getId().toString(),
				Map.of("op", "CREATE"));
		return team;
	}

	@Transactional
	public Team rename(long id, String name, long actorId) {
		Team team = get(id);
		String trimmed = name.trim();
		if (this.teams.existsByNameIgnoreCaseAndIdNot(trimmed, id)) {
			throw ApiException.field("name", "team.nameTaken");
		}
		team.rename(trimmed);
		this.audit.record(AuditAction.TEAM_CHANGED, actorId, null, "TEAM", String.valueOf(id), Map.of("op", "RENAME"));
		return team;
	}

	/** FR-4.15.4, BR-14: servisi olan ekip silinemez. */
	@Transactional
	public void delete(long id, long actorId) {
		Team team = get(id);
		if (this.services.countByTeamId(id) > 0) {
			throw ApiException.conflict("team.hasServices");
		}
		this.membershipCleanups.orderedStream().forEach(c -> c.teamDeleting(id));
		this.teams.delete(team);
		this.audit.record(AuditAction.TEAM_CHANGED, actorId, null, "TEAM", String.valueOf(id), Map.of("op", "DELETE"));
	}

	/**
	 * FR-4.15.2, FR-4.15.3: üyeleri belirler. Çıkarılan üyeler rotasyondan ve gelecekteki takaslardan çıkar; bu
	 * nöbetçisiz aralık oluşturuyorsa {@code confirmGaps} olmadan 409 ve aralık listesi döner (4.15-A1).
	 */
	@Transactional
	public Team setMembers(long id, Set<Long> userIds, boolean confirmGaps, long actorId) {
		Team team = get(id);
		List<User> newMembers = this.users.findByIdIn(userIds);
		if (newMembers.size() != userIds.size()
				|| newMembers.stream().anyMatch(u -> !u.isActive() && !isCurrentMember(team, u))) {
			throw ApiException.field("userIds", "team.membersMustBeActive");
		}
		Set<Long> removed = team.getMembers().stream().map(User::getId).collect(Collectors.toCollection(HashSet::new));
		removed.removeAll(userIds);
		if (!removed.isEmpty() && !confirmGaps) {
			List<TimeRange> gaps = this.membershipCleanups.orderedStream()
				.flatMap(c -> c.gapsIfRemoved(id, removed).stream())
				.toList();
			if (!gaps.isEmpty()) {
				throw ApiException.conflict("oncall.gapsCreated", Map.of("gaps", gaps));
			}
		}
		team.setMembers(new HashSet<>(newMembers));
		if (!removed.isEmpty()) {
			removeMembers(id, removed);
		}
		this.audit.record(AuditAction.TEAM_CHANGED, actorId, null, "TEAM", String.valueOf(id),
				Map.of("op", "MEMBERS", "removed", removed.toString()));
		return team;
	}

	private void removeMembers(long teamId, Set<Long> userIds) {
		if (!userIds.isEmpty()) {
			this.membershipCleanups.orderedStream().forEach(c -> c.removeMembers(teamId, userIds));
		}
	}

	private static boolean isCurrentMember(Team team, User user) {
		return team.getMembers().stream().anyMatch(m -> m.getId().equals(user.getId()));
	}

}
