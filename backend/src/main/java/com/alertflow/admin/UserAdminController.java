package com.alertflow.admin;

import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.CurrentUserIdProvider;

/** {@code /api/v1/admin/users} (PRD 9). URL kuralı yalnızca SYSTEM_ADMIN'e izin verir. */
@RestController
@RequestMapping("/api/v1/admin/users")
class UserAdminController {

	private final UserAdminService service;

	private final CurrentUserIdProvider currentUser;

	UserAdminController(UserAdminService service, CurrentUserIdProvider currentUser) {
		this.service = service;
		this.currentUser = currentUser;
	}

	record UserRequest(@NotBlank(message = "{validation.required}") @Size(max = 60, message = "{validation.max60}") String firstName,
			@NotBlank(message = "{validation.required}") @Size(max = 60, message = "{validation.max60}") String lastName,
			@NotBlank(message = "{validation.required}") @Email(message = "{validation.email}") @Size(max = 254) String email,
			@NotEmpty(message = "{user.rolesRequired}") Set<Role> roles) {

		UserAdminService.UserCommand toCommand() {
			return new UserAdminService.UserCommand(this.firstName, this.lastName, this.email, this.roles);
		}
	}

	record UserResponse(long id, String firstName, String lastName, String email, List<Role> roles,
			UserStatus status, boolean telegramLinked) {

		static UserResponse from(User u) {
			return new UserResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(),
					u.getRoles().stream().sorted().toList(), u.getStatus(), u.getTelegramChatId() != null);
		}
	}

	@GetMapping
	List<UserResponse> list() {
		return this.service.list().stream().map(UserResponse::from).toList();
	}

	@PostMapping
	UserResponse create(@Valid @RequestBody UserRequest body) {
		return UserResponse.from(this.service.create(body.toCommand(), actor()));
	}

	@PatchMapping("/{id}")
	UserResponse update(@PathVariable long id, @Valid @RequestBody UserRequest body) {
		return UserResponse.from(this.service.update(id, body.toCommand(), actor()));
	}

	@GetMapping("/{id}/deactivation-impact")
	List<String> impact(@PathVariable long id) {
		return this.service.deactivationImpact(id);
	}

	@PostMapping("/{id}/deactivate")
	ResponseEntity<Void> deactivate(@PathVariable long id) {
		this.service.deactivate(id, actor());
		return ResponseEntity.noContent().build();
	}

	private long actor() {
		return this.currentUser.currentUserId().orElseThrow();
	}

}
