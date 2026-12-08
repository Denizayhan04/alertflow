package com.alertflow.oncall;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.admin.Team;
import com.alertflow.admin.TeamService;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.CurrentUserIdProvider;
import com.alertflow.common.time.AppTime;

/** Nöbet takvimi uçları (PRD 9): {@code /teams}, {@code /teams/{id}/schedule}, {@code /admin/teams/{id}/rotation|swaps}. */
@RestController
class OnCallController {

	private final OnCallService onCall;

	private final TeamService teams;

	private final UserAccountService users;

	private final CurrentUserIdProvider currentUser;

	OnCallController(OnCallService onCall, TeamService teams, UserAccountService users, CurrentUserIdProvider currentUser) {
		this.onCall = onCall;
		this.teams = teams;
		this.users = users;
		this.currentUser = currentUser;
	}

	record TeamRef(long id, String name) {
	}

	record Person(long id, String name, boolean active) {
	}

	record SegmentResponse(OffsetDateTime startsAt, OffsetDateTime endsAt, Long userId, String userName, String source) {
	}

	record SwapResponse(long id, OffsetDateTime startsAt, OffsetDateTime endsAt, Long replacementUserId,
			String replacementName, boolean started) {
	}

	record RotationResponse(int handoverDay, LocalTime handoverTime, LocalDate startDate, List<Person> members) {
	}

	/** {@code eligible}: rotasyona ve takasa seçilebilecek ekip üyeleri (aktif, nöbetçi mühendis). */
	record ScheduleResponse(TeamRef team, Person current, List<SegmentResponse> segments, List<SegmentResponse> gaps,
			List<SwapResponse> swaps, RotationResponse rotation, List<Person> eligible) {
	}

	record RotationRequest(@NotNull(message = "{validation.required}") Integer handoverDay, LocalTime handoverTime, LocalDate startDate, List<Long> memberUserIds,
			boolean confirmGaps) {

		OnCallService.RotationCommand command() {
			return new OnCallService.RotationCommand(this.handoverDay, this.handoverTime, this.startDate, this.memberUserIds,
					this.confirmGaps);
		}
	}

	record SwapRequest(LocalDateTime startsAt, LocalDateTime endsAt, Long replacementUserId) {
	}

	@GetMapping("/api/v1/teams")
	List<TeamRef> teams() {
		return this.teams.list().stream().map(t -> new TeamRef(t.getId(), t.getName())).toList();
	}

	@GetMapping("/api/v1/teams/{id}/schedule")
	ScheduleResponse schedule(@PathVariable long id, @RequestParam(defaultValue = "4") int weeks) {
		OnCallService.Schedule s = this.onCall.schedule(id, Math.clamp(weeks, 1, 8));
		Team team = this.teams.get(id);
		Set<Long> ids = new HashSet<>();
		s.segments().forEach(x -> ids.add(x.userId()));
		s.swaps().forEach(x -> ids.add(x.getReplacementUserId()));
		s.rotation().ifPresent(r -> ids.addAll(r.getMemberUserIds()));
		ids.add(s.current().userId());
		ids.remove(null);
		Map<Long, User> byId = this.users.findByIds(ids);
		return new ScheduleResponse(new TeamRef(team.getId(), team.getName()), person(byId, s.current().userId()),
				segments(s.segments(), byId), segments(s.gaps(), byId),
				s.swaps().stream().map(w -> swap(w, byId)).toList(),
				s.rotation().map(r -> rotation(r, byId)).orElse(null), eligible(team));
	}

	@GetMapping("/api/v1/admin/teams/{id}/rotation")
	ResponseEntity<RotationResponse> rotation(@PathVariable long id) {
		return this.onCall.currentRotation(id)
			.map(r -> ResponseEntity.ok(rotation(r, this.users.findByIds(r.getMemberUserIds()))))
			.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@PostMapping("/api/v1/admin/teams/{id}/rotation/preview")
	List<SegmentResponse> preview(@PathVariable long id, @Valid @RequestBody RotationRequest body) {
		List<OnCallCalculator.Segment> segments = this.onCall.previewRotation(id, body.command());
		return segments(segments, this.users.findByIds(body.memberUserIds()));
	}

	@PutMapping("/api/v1/admin/teams/{id}/rotation")
	RotationResponse saveRotation(@PathVariable long id, @Valid @RequestBody RotationRequest body) {
		RotationVersion saved = this.onCall.saveRotation(id, body.command(), actor());
		return rotation(saved, this.users.findByIds(saved.getMemberUserIds()));
	}

	@PostMapping("/api/v1/admin/teams/{id}/swaps")
	SwapResponse addSwap(@PathVariable long id, @RequestBody SwapRequest body) {
		ShiftSwap swap = this.onCall.addSwap(id,
				new OnCallService.SwapCommand(body.startsAt(), body.endsAt(), body.replacementUserId()), actor());
		return swap(swap, this.users.findByIds(List.of(swap.getReplacementUserId())));
	}

	@DeleteMapping("/api/v1/admin/teams/{id}/swaps/{swapId}")
	ResponseEntity<Void> deleteSwap(@PathVariable long id, @PathVariable long swapId) {
		this.onCall.deleteSwap(id, swapId, actor());
		return ResponseEntity.noContent().build();
	}

	private static List<SegmentResponse> segments(List<OnCallCalculator.Segment> segments, Map<Long, User> byId) {
		return segments.stream()
			.map(s -> new SegmentResponse(AppTime.toApi(s.start()), AppTime.toApi(s.end()), s.userId(),
					s.userId() == null || !byId.containsKey(s.userId()) ? null : byId.get(s.userId()).fullName(),
					s.source() == null ? null : s.source().name()))
			.toList();
	}

	private SwapResponse swap(ShiftSwap s, Map<Long, User> byId) {
		User u = s.getReplacementUserId() == null ? null : byId.get(s.getReplacementUserId());
		return new SwapResponse(s.getId(), AppTime.toApi(s.getStartsAt()), AppTime.toApi(s.getEndsAt()),
				s.getReplacementUserId(), u == null ? null : u.fullName(), this.onCall.hasStarted(s));
	}

	private static RotationResponse rotation(RotationVersion r, Map<Long, User> byId) {
		List<Person> members = new ArrayList<>();
		for (Long id : r.getMemberUserIds()) {
			Person p = person(byId, id);
			if (p != null) {
				members.add(p);
			}
		}
		return new RotationResponse(r.getHandoverDay(), r.getHandoverTime(), r.getStartDate(), members);
	}

	private static List<Person> eligible(Team team) {
		return team.getMembers()
			.stream()
			.filter(u -> u.isActive() && u.hasRole(com.alertflow.admin.Role.ON_CALL_ENGINEER))
			.sorted(Comparator.comparing(User::fullName))
			.map(u -> new Person(u.getId(), u.fullName(), true))
			.toList();
	}

	private static Person person(Map<Long, User> byId, Long id) {
		if (id == null || !byId.containsKey(id)) {
			return null;
		}
		User u = byId.get(id);
		return new Person(u.getId(), u.fullName(), u.isActive());
	}

	private long actor() {
		return this.currentUser.currentUserId().orElseThrow();
	}

}
