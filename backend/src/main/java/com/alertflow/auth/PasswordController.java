package com.alertflow.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Parola uçları (PRD 9). */
@RestController
class PasswordController {

	private final PasswordService passwords;

	private final SecurityCurrentUser currentUser;

	PasswordController(PasswordService passwords, SecurityCurrentUser currentUser) {
		this.passwords = passwords;
		this.currentUser = currentUser;
	}

	record ResetRequest(String email) {
	}

	record ResetConfirm(String token, String password) {
	}

	record ChangeRequest(String currentPassword, String newPassword) {
	}

	@PostMapping("/api/v1/public/password-reset/request")
	ResponseEntity<Void> request(@RequestBody ResetRequest body) {
		this.passwords.requestReset(body.email());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/v1/public/password-reset/confirm")
	ResponseEntity<Void> confirm(@RequestBody ResetConfirm body) {
		this.passwords.confirmReset(body.token(), body.password());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/v1/me/password")
	ResponseEntity<Void> change(@RequestBody ChangeRequest body) {
		this.passwords.change(this.currentUser.currentUserId().orElseThrow(), body.currentPassword(),
				body.newPassword());
		return ResponseEntity.noContent().build();
	}

}
