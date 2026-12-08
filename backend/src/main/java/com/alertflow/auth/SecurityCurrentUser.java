package com.alertflow.auth;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.alertflow.common.audit.CurrentUserIdProvider;

@Component
class SecurityCurrentUser implements CurrentUserIdProvider {

	@Override
	public Optional<Long> currentUserId() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
			return Optional.of(user.id());
		}
		return Optional.empty();
	}

}
