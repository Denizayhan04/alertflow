package com.alertflow.oncall;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.Role;
import com.alertflow.admin.Team;
import com.alertflow.admin.TeamMembershipCleanup;
import com.alertflow.admin.TeamService;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserCleanup;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.Messages;
import com.alertflow.common.time.AppTime;
import com.alertflow.common.time.TimeRange;
import com.alertflow.notification.MailService;

/**
 * Nöbet Takvimini Yönet (UC-9, PRD 6.4, 7.11). Ekipten üye çıkarma ve kullanıcı kapatma temizliğini de yapar.
 */
@Service
public class OnCallService implements UserCleanup, TeamMembershipCleanup {

	static final Duration HORIZON = Duration.ofDays(28);

	private final RotationVersionRepository rotations;

	private final ShiftSwapRepository swaps;

	private final TeamService teams;

	private final UserAccountService users;

	private final MailService mail;

	private final AuditService audit;

	private final Messages messages;

	private final Clock clock;

	OnCallService(RotationVersionRepository rotations, ShiftSwapRepository swaps, TeamService teams,
			UserAccountService users, MailService mail, AuditService audit, Messages messages, Clock clock) {
		this.rotations = rotations;
		this.swaps = swaps;
		this.teams = teams;
		this.users = users;
		this.mail = mail;
		this.audit = audit;
		this.messages = messages;
		this.clock = clock;
	}

	public record RotationCommand(int handoverDay, LocalTime handoverTime, LocalDate startDate, List<Long> memberUserIds,
			boolean confirmGaps) {
	}

	public record SwapCommand(LocalDateTime startsAt, LocalDateTime endsAt, Long replacementUserId) {
	}

	record Schedule(OnCallCalculator.Assignment current, List<OnCallCalculator.Segment> segments,
			List<OnCallCalculator.Segment> gaps, List<ShiftSwap> swaps, Optional<RotationVersion> rotation) {
	}

	/** PRD 6.4 onCall(team, t): o anki nöbetçinin kimliği, yoksa boş. 1b'de yükseltme Kademe 1 için kullanır. */
	@Transactional(readOnly = true)
	public Optional<Long> onCall(long teamId, Instant t) {
		List<OnCallCalculator.RotationSpec> versions = specs(teamId);
		List<OnCallCalculator.SwapSpec> swapSpecs = swapSpecs(teamId);
		return Optional.ofNullable(OnCallCalculator.onCall(versions, swapSpecs, t, activeAmong(versions, swapSpecs)).userId());
	}

	/**
	 * Nöbet yükü (FR-4.8.5, PRD 6.4): [from, to) aralığında kişi başına toplam nöbet süresi, tüm ekiplerin rotasyon
	 * sürümleri ve takaslarıyla. Geçmişte nöbet tutmuş, bugün pasif kişiler de sayılır.
	 */
	@Transactional(readOnly = true)
	public Map<Long, Duration> onCallDurations(Instant from, Instant to) {
		Set<Long> teamIds = new java.util.TreeSet<>();
		this.rotations.findAll().forEach(r -> teamIds.add(r.getTeamId()));
		this.swaps.findAll().forEach(s -> teamIds.add(s.getTeamId()));
		Map<Long, Duration> result = new java.util.HashMap<>();
		for (long teamId : teamIds) {
			for (OnCallCalculator.Segment seg : OnCallCalculator.segments(specs(teamId), swapSpecs(teamId), from, to,
					id -> true)) {
				if (seg.userId() != null) {
					result.merge(seg.userId(), Duration.between(seg.start(), seg.end()), Duration::plus);
				}
			}
		}
		return result;
	}

	/** FR-4.11.8: (from, to] aralığında başlayan, nöbetçisi olan vardiyalar; ekip kimliğine göre. */
	@Transactional(readOnly = true)
	Map<Team, List<OnCallCalculator.Segment>> shiftsStartingBetween(Instant from, Instant to) {
		Instant now = this.clock.instant();
		Map<Team, List<OnCallCalculator.Segment>> result = new java.util.LinkedHashMap<>();
		for (Team team : this.teams.list()) {
			List<OnCallCalculator.RotationSpec> versions = specs(team.getId());
			List<OnCallCalculator.SwapSpec> swapSpecs = swapSpecs(team.getId());
			List<OnCallCalculator.Segment> starting = OnCallCalculator
				.segments(versions, swapSpecs, now, to.plusSeconds(1), activeAmong(versions, swapSpecs))
				.stream()
				.filter(s -> s.userId() != null && s.start().isAfter(from) && !s.start().isAfter(to))
				.toList();
			if (!starting.isEmpty()) {
				result.put(team, starting);
			}
		}
		return result;
	}

	/** FR-4.11.5: şu anki nöbetçi ve önümüzdeki haftaların takvimi. */
	@Transactional(readOnly = true)
	Schedule schedule(long teamId, int weeks) {
		this.teams.get(teamId);
		Instant now = this.clock.instant();
		List<OnCallCalculator.RotationSpec> versions = specs(teamId);
		List<OnCallCalculator.SwapSpec> swapSpecs = swapSpecs(teamId);
		Predicate<Long> active = activeAmong(versions, swapSpecs);
		Instant to = now.plus(Duration.ofDays(7L * weeks));
		List<OnCallCalculator.Segment> segments = OnCallCalculator.segments(versions, swapSpecs, now, to, active);
		List<ShiftSwap> upcoming = this.swaps.findByTeamIdOrderByStartsAtAsc(teamId)
			.stream()
			.filter(s -> s.getEndsAt().isAfter(now))
			.toList();
		return new Schedule(OnCallCalculator.onCall(versions, swapSpecs, now, active), segments,
				segments.stream().filter(s -> s.userId() == null).toList(), upcoming,
				this.rotations.findByTeamIdAndEffectiveToIsNull(teamId));
	}

	@Transactional(readOnly = true)
	Optional<RotationVersion> currentRotation(long teamId) {
		this.teams.get(teamId);
		return this.rotations.findByTeamIdAndEffectiveToIsNull(teamId);
	}

	/** 4.11-A1: kaydetmeden önce 4 haftalık önizleme ve boşluklar. */
	@Transactional(readOnly = true)
	List<OnCallCalculator.Segment> previewRotation(long teamId, RotationCommand cmd) {
		Team team = this.teams.get(teamId);
		validateRotation(team, cmd);
		Instant now = this.clock.instant();
		List<OnCallCalculator.RotationSpec> versions = withNewVersion(teamId, cmd, now);
		List<OnCallCalculator.SwapSpec> swapSpecs = swapSpecs(teamId);
		return OnCallCalculator.segments(versions, swapSpecs, now, now.plus(HORIZON), activeAmong(versions, swapSpecs));
	}

	/** FR-4.11.1, FR-4.11.2, FR-4.11.6, FR-4.11.9: yeni sürüm eklenir, eski sürüm kapatılır. */
	@Transactional
	RotationVersion saveRotation(long teamId, RotationCommand cmd, long actorId) {
		Team team = this.teams.get(teamId);
		validateRotation(team, cmd);
		Instant now = this.clock.instant();
		if (!cmd.confirmGaps()) {
			List<OnCallCalculator.RotationSpec> versions = withNewVersion(teamId, cmd, now);
			List<OnCallCalculator.SwapSpec> swapSpecs = swapSpecs(teamId);
			throwIfGaps(OnCallCalculator.gaps(versions, swapSpecs, now, now.plus(HORIZON), activeAmong(versions, swapSpecs)));
		}
		closeCurrent(teamId, now);
		RotationVersion created = this.rotations.save(new RotationVersion(teamId, cmd.handoverDay(), cmd.handoverTime(),
				cmd.startDate(), now, cmd.memberUserIds(), actorId));
		this.audit.record(AuditAction.ROTATION_CHANGED, actorId, null, "TEAM", String.valueOf(teamId), null);
		return created;
	}

	/** FR-4.11.3, FR-4.11.7, 4.11-A2, 4.11-A3. */
	@Transactional
	ShiftSwap addSwap(long teamId, SwapCommand cmd, long actorId) {
		Team team = this.teams.get(teamId);
		Instant now = this.clock.instant();
		Instant start = AppTime.fromLocal(cmd.startsAt());
		Instant end = AppTime.fromLocal(cmd.endsAt());
		if (start == null || end == null || !end.isAfter(start) || !end.isAfter(now)) {
			throw ApiException.field("endsAt", "oncall.swapRange");
		}
		if (cmd.replacementUserId() == null || !isEligible(team, cmd.replacementUserId())) {
			throw ApiException.field("replacementUserId", "oncall.swapReplacement");
		}
		List<ShiftSwap> existing = this.swaps.findByTeamIdOrderByStartsAtAsc(teamId);
		if (existing.stream().anyMatch(s -> s.overlaps(start, end))) {
			throw ApiException.field("startsAt", "oncall.swapOverlap");
		}
		ShiftSwap swap = this.swaps.save(new ShiftSwap(teamId, start, end, cmd.replacementUserId(), actorId, now));
		this.audit.record(AuditAction.SWAP_CREATED, actorId, null, "TEAM", String.valueOf(teamId),
				Map.of("swapId", swap.getId()));
		notifySwap(team, swap);
		return swap;
	}

	/** Gelecekteki takas silinebilir; başlamış takas silinemez (PRD 6.4). */
	@Transactional
	void deleteSwap(long teamId, long swapId, long actorId) {
		ShiftSwap swap = this.swaps.findById(swapId)
			.filter(s -> s.getTeamId() == teamId)
			.orElseThrow(ApiException::notFound);
		if (hasStarted(swap)) {
			throw ApiException.conflict("oncall.swapStarted");
		}
		this.swaps.delete(swap);
		this.audit.record(AuditAction.SWAP_DELETED, actorId, null, "TEAM", String.valueOf(teamId),
				Map.of("swapId", swapId));
	}

	boolean hasStarted(ShiftSwap swap) {
		return !swap.getStartsAt().isAfter(this.clock.instant());
	}

	// --- Ekip üyeliği temizliği (FR-4.15.3, 4.15-A1)

	@Override
	@Transactional(readOnly = true)
	public List<TimeRange> gapsIfRemoved(long teamId, Set<Long> userIds) {
		Instant now = this.clock.instant();
		List<OnCallCalculator.RotationSpec> versions = new ArrayList<>(specs(teamId));
		Optional<RotationVersion> current = this.rotations.findByTeamIdAndEffectiveToIsNull(teamId);
		if (current.isPresent()) {
			versions.removeIf(v -> v.to() == null);
			OnCallCalculator.RotationSpec spec = current.get().spec();
			versions.add(new OnCallCalculator.RotationSpec(spec.from(), now, spec.startDate(), spec.handoverTime(), spec.members()));
			versions.add(new OnCallCalculator.RotationSpec(now, null, spec.startDate(), spec.handoverTime(),
					without(spec.members(), userIds)));
		}
		List<OnCallCalculator.SwapSpec> swapSpecs = swapSpecs(teamId).stream()
			.filter(s -> !(userIds.contains(s.replacementUserId()) && s.startsAt().isAfter(now)))
			.toList();
		return toRanges(OnCallCalculator.gaps(versions, swapSpecs, now, now.plus(HORIZON), activeAmong(versions, swapSpecs)));
	}

	@Override
	public void removeMembers(long teamId, Set<Long> userIds) {
		removeFromRotation(teamId, userIds);
		deleteFutureSwaps(this.swaps.findByTeamIdOrderByStartsAtAsc(teamId), userIds);
	}

	@Override
	public void teamDeleting(long teamId) {
		this.swaps.deleteAll(this.swaps.findByTeamIdOrderByStartsAtAsc(teamId));
		this.rotations.deleteAll(this.rotations.findByTeamIdOrderByEffectiveFromAsc(teamId));
		this.rotations.flush();
	}

	// --- Kullanıcı kapatma / rol kaldırma temizliği (FR-4.14.5, 4.14-A3)

	@Override
	public List<String> describeImpact(User user) {
		List<String> lines = new ArrayList<>();
		for (RotationVersion v : this.rotations.findByEffectiveToIsNull()) {
			if (v.getMemberUserIds().contains(user.getId())) {
				lines.add(this.messages.get("impact.rotation", this.teams.get(v.getTeamId()).getName()));
			}
		}
		Instant now = this.clock.instant();
		this.swaps.findByReplacementUserId(user.getId())
			.stream()
			.filter(s -> s.getStartsAt().isAfter(now))
			.collect(Collectors.groupingBy(ShiftSwap::getTeamId, Collectors.counting()))
			.forEach((teamId, count) -> lines.add(this.messages.get("impact.swaps", this.teams.get(teamId).getName(), count)));
		return lines;
	}

	@Override
	public void removeUser(long userId, Reason reason) {
		if (reason == Reason.SUPERVISOR_ROLE_REMOVED) {
			return;
		}
		for (RotationVersion v : this.rotations.findByEffectiveToIsNull()) {
			if (v.getMemberUserIds().contains(userId)) {
				removeFromRotation(v.getTeamId(), Set.of(userId));
			}
		}
		if (reason == Reason.DEACTIVATED) {
			deleteFutureSwaps(this.swaps.findByReplacementUserId(userId), Set.of(userId));
		}
	}

	// --- yardımcılar

	private void validateRotation(Team team, RotationCommand cmd) {
		if (cmd.handoverDay() < 1 || cmd.handoverDay() > 7 || cmd.handoverTime() == null) {
			throw ApiException.field("handoverDay", "validation.required");
		}
		if (cmd.startDate() == null || cmd.startDate().getDayOfWeek().getValue() != cmd.handoverDay()) {
			throw ApiException.field("startDate", "oncall.handoverDay");
		}
		if (cmd.memberUserIds() == null || cmd.memberUserIds().isEmpty()) {
			throw ApiException.field("memberUserIds", "oncall.membersRequired");
		}
		if (new HashSet<>(cmd.memberUserIds()).size() != cmd.memberUserIds().size()
				|| !cmd.memberUserIds().stream().allMatch(id -> isEligible(team, id))) {
			throw ApiException.field("memberUserIds", "oncall.memberNotEligible");
		}
	}

	/** FR-4.11.2: ekibin ON_CALL_ENGINEER rolündeki aktif üyesi. */
	private static boolean isEligible(Team team, long userId) {
		return team.getMembers()
			.stream()
			.anyMatch(u -> u.getId() == userId && u.isActive() && u.hasRole(Role.ON_CALL_ENGINEER));
	}

	private List<OnCallCalculator.RotationSpec> withNewVersion(long teamId, RotationCommand cmd, Instant now) {
		List<OnCallCalculator.RotationSpec> versions = new ArrayList<>();
		for (OnCallCalculator.RotationSpec v : specs(teamId)) {
			versions.add(v.to() == null ? new OnCallCalculator.RotationSpec(v.from(), now, v.startDate(), v.handoverTime(), v.members()) : v);
		}
		versions.add(new OnCallCalculator.RotationSpec(now, null, cmd.startDate(), cmd.handoverTime(), cmd.memberUserIds()));
		return versions;
	}

	private void closeCurrent(long teamId, Instant now) {
		this.rotations.findByTeamIdAndEffectiveToIsNull(teamId).ifPresent(current -> {
			current.close(now);
			this.rotations.saveAndFlush(current);
		});
	}

	private void removeFromRotation(long teamId, Set<Long> userIds) {
		this.rotations.findByTeamIdAndEffectiveToIsNull(teamId).ifPresent(current -> {
			if (current.getMemberUserIds().stream().noneMatch(userIds::contains)) {
				return;
			}
			Instant now = this.clock.instant();
			current.close(now);
			this.rotations.saveAndFlush(current);
			this.rotations.save(current.successor(now, without(current.getMemberUserIds(), userIds), null));
		});
	}

	private void deleteFutureSwaps(List<ShiftSwap> candidates, Set<Long> userIds) {
		Instant now = this.clock.instant();
		this.swaps.deleteAll(candidates.stream()
			.filter(s -> userIds.contains(s.getReplacementUserId()) && s.getStartsAt().isAfter(now))
			.toList());
	}

	/** FR-4.11.7: yerine geçen kişiye ve aralıkta rotasyona göre nöbetçi olan kişilere e-posta. */
	private void notifySwap(Team team, ShiftSwap swap) {
		List<OnCallCalculator.RotationSpec> versions = specs(team.getId());
		Set<Long> recipients = new LinkedHashSet<>();
		recipients.add(swap.getReplacementUserId());
		OnCallCalculator.segments(versions, List.of(), swap.getStartsAt(), swap.getEndsAt(), activeAmong(versions, List.of()))
			.stream()
			.map(OnCallCalculator.Segment::userId)
			.filter(java.util.Objects::nonNull)
			.forEach(recipients::add);
		Map<Long, User> byId = this.users.findByIds(recipients);
		String range = AppTime.display(swap.getStartsAt()) + " - " + AppTime.display(swap.getEndsAt());
		String replacementName = byId.get(swap.getReplacementUserId()).fullName();
		for (Long id : recipients) {
			User user = byId.get(id);
			this.mail.send(user.getEmail(), this.messages.get("mail.swap.subject", team.getName()), "swap",
					Map.of("firstName", user.getFirstName(), "teamName", team.getName(), "range", range,
							"replacementName", replacementName, "link", this.mail.link("/nobet")));
		}
	}

	private List<OnCallCalculator.RotationSpec> specs(long teamId) {
		return this.rotations.findByTeamIdOrderByEffectiveFromAsc(teamId).stream().map(RotationVersion::spec).toList();
	}

	private List<OnCallCalculator.SwapSpec> swapSpecs(long teamId) {
		return this.swaps.findByTeamIdOrderByStartsAtAsc(teamId).stream().map(ShiftSwap::spec).toList();
	}

	private Predicate<Long> activeAmong(List<OnCallCalculator.RotationSpec> versions, List<OnCallCalculator.SwapSpec> swapSpecs) {
		Set<Long> ids = Stream.concat(versions.stream().flatMap(v -> v.members().stream()),
				swapSpecs.stream().map(OnCallCalculator.SwapSpec::replacementUserId))
			.filter(java.util.Objects::nonNull)
			.collect(Collectors.toSet());
		Set<Long> active = this.users.findByIds(ids)
			.values()
			.stream()
			.filter(User::isActive)
			.map(User::getId)
			.collect(Collectors.toSet());
		return active::contains;
	}

	private void throwIfGaps(List<OnCallCalculator.Segment> gaps) {
		if (!gaps.isEmpty()) {
			throw ApiException.conflict("oncall.gapsCreated", Map.of("gaps", toRanges(gaps)));
		}
	}

	static List<TimeRange> toRanges(List<OnCallCalculator.Segment> segments) {
		return segments.stream().map(s -> new TimeRange(AppTime.toApi(s.start()), AppTime.toApi(s.end()))).toList();
	}

	private static List<Long> without(List<Long> members, Set<Long> removed) {
		return members.stream().filter(id -> !removed.contains(id)).toList();
	}

}
