package com.alertflow.auth;

import java.util.List;

import com.alertflow.admin.Role;
import com.alertflow.admin.User;

/** {@code GET /api/v1/auth/me} yanıtı (UI-1, UI-2). */
record MeResponse(long id, String firstName, String lastName, String email, List<Role> roles,
		boolean telegramLinked) {

	static MeResponse from(User user) {
		return new MeResponse(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
				user.getRoles().stream().sorted().toList(), user.getTelegramChatId() != null);
	}

}
