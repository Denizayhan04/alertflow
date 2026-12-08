package com.alertflow.admin;

import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;

/**
 * Kullanıcıları Yönet (UC-12, PRD 7.14).
 */
@Service
public class UserAdminService {

	private final UserRepository users;

	private final List<UserCleanup> cleanups;

	private final ApplicationEventPublisher events;

	private final AuditService audit;

	private final Clock clock;

	UserAdminService(UserRepository users, List<UserCleanup> cleanups, ApplicationEventPublisher events,
			AuditService audit, Clock clock) {
		this.users = users;
		this.cleanups = cleanups;
		this.events = events;
		this.audit = audit;
		this.clock = clock;
	}

	public record UserCommand(String firstName, String lastName, String email, Set<Role> roles) {
	}

	@Transactional(readOnly = true)
	public List<User> list() {
		return this.users.findAllByOrderByFirstNameAscLastNameAsc();
	}

	/** FR-4.14.1, FR-4.14.2: kullanıcı "Etkinleştirme bekliyor" durumunda eklenir, bağlantı e-postayla gider. */
	@Transactional
	public User create(UserCommand cmd, long actorId) {
		String email = User.normalizeEmail(cmd.email());
		if (this.users.findByEmail(email).isPresent()) {
			throw ApiException.field("email", "user.emailTaken");
		}
		User user = this.users.save(new User(cmd.firstName().trim(), cmd.lastName().trim(), email,
				UserStatus.PENDING_ACTIVATION, cmd.roles(), this.clock.instant()));
		this.events.publishEvent(new UserCreatedEvent(user.getId()));
		this.audit.record(AuditAction.USER_CREATED, actorId, null, "USER", user.getId().toString(), null);
		return user;
	}

	/** FR-4.14.4; rol kaldırılınca rotasyon / kademe temizliği (PRD 7.14). */
	@Transactional
	public User update(long id, UserCommand cmd, long actorId) {
		User user = this.users.findById(id).orElseThrow(ApiException::notFound);
		String email = User.normalizeEmail(cmd.email());
		if (this.users.existsByEmailAndIdNot(email, id)) {
			throw ApiException.field("email", "user.emailTaken");
		}
		Set<Role> removed = EnumSet.noneOf(Role.class);
		removed.addAll(user.getRoles());
		removed.removeAll(cmd.roles());
		if (removed.contains(Role.SYSTEM_ADMIN) && user.isActive() && isLastActiveAdmin(user)) {
			throw ApiException.conflict("user.lastAdminRole");
		}
		user.update(cmd.firstName().trim(), cmd.lastName().trim(), email, cmd.roles());
		if (removed.contains(Role.ON_CALL_ENGINEER)) {
			this.cleanups.forEach(c -> c.removeUser(id, UserCleanup.Reason.ON_CALL_ROLE_REMOVED));
		}
		if (removed.contains(Role.SUPERVISOR)) {
			this.cleanups.forEach(c -> c.removeUser(id, UserCleanup.Reason.SUPERVISOR_ROLE_REMOVED));
		}
		this.audit.record(AuditAction.USER_UPDATED, actorId, null, "USER", String.valueOf(id),
				Map.of("removedRoles", removed.toString()));
		return user;
	}

	/** 4.14-A3: kapatmadan önce kullanıcının yer aldığı rotasyon, takas ve kademeler. */
	@Transactional(readOnly = true)
	public List<String> deactivationImpact(long id) {
		User user = this.users.findById(id).orElseThrow(ApiException::notFound);
		List<String> lines = new ArrayList<>();
		this.cleanups.forEach(c -> lines.addAll(c.describeImpact(user)));
		return lines;
	}

	/** FR-4.14.5, FR-4.14.7, BR-13. */
	@Transactional
	public void deactivate(long id, long actorId) {
		User user = this.users.findById(id).orElseThrow(ApiException::notFound);
		if (id == actorId) {
			throw ApiException.conflict("user.cannotDeactivateSelf");
		}
		if (user.hasRole(Role.SYSTEM_ADMIN) && user.isActive() && isLastActiveAdmin(user)) {
			throw ApiException.conflict("user.lastAdmin");
		}
		if (user.getStatus() == UserStatus.DEACTIVATED || user.getStatus() == UserStatus.ANONYMIZED) {
			return;
		}
		user.deactivate(this.clock.instant());
		this.cleanups.forEach(c -> c.removeUser(id, UserCleanup.Reason.DEACTIVATED));
		this.audit.record(AuditAction.USER_DEACTIVATED, actorId, null, "USER", String.valueOf(id), null);
	}

	private boolean isLastActiveAdmin(User user) {
		return this.users.findActiveByRole(Role.SYSTEM_ADMIN).stream().allMatch(u -> u.getId().equals(user.getId()));
	}

}
