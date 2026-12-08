package com.alertflow.auth;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserStatus;

/**
 * Her istekte oturumdaki kullanıcının durumunu ve rollerini veritabanından tazeler (PRD 7.1).
 * Kapatılmış (DEACTIVATED) veya silinmiş kullanıcının oturumu düşer; rol değişikliği hemen geçerli olur.
 */
class ActiveUserFilter extends OncePerRequestFilter {

	private final UserAccountService users;

	private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

	ActiveUserFilter(UserAccountService users) {
		this.users = users;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Authentication auth = this.contextHolder.getContext().getAuthentication();
		if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser principal) {
			Optional<User> user = this.users.findById(principal.id());
			if (user.isEmpty() || user.get().getStatus() != UserStatus.ACTIVE) {
				HttpSession session = request.getSession(false);
				if (session != null) {
					session.invalidate();
				}
				this.contextHolder.clearContext();
			}
			else {
				AuthenticatedUser fresh = AuthenticatedUser.from(user.get());
				var context = this.contextHolder.createEmptyContext();
				context.setAuthentication(
						UsernamePasswordAuthenticationToken.authenticated(fresh, null, fresh.authorities()));
				this.contextHolder.setContext(context);
			}
		}
		chain.doFilter(request, response);
	}

}
