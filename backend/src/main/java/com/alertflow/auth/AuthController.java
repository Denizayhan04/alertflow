package com.alertflow.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.audit.ClientIp;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;

/**
 * Giriş, çıkış ve oturumdaki kullanıcı (PRD 7.1, 9).
 */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

	private final LoginService loginService;

	private final UserAccountService users;

	private final AuditService audit;

	private final SecurityContextRepository contextRepository;

	private final CsrfTokenRepository csrfTokenRepository;

	private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

	AuthController(LoginService loginService, UserAccountService users, AuditService audit,
			SecurityContextRepository contextRepository, CsrfTokenRepository csrfTokenRepository) {
		this.loginService = loginService;
		this.users = users;
		this.audit = audit;
		this.contextRepository = contextRepository;
		this.csrfTokenRepository = csrfTokenRepository;
	}

	@PostMapping("/login")
	MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		AuthenticatedUser user = this.loginService.login(body.email(), body.password(), ClientIp.of(request));

		// Session fixation koruması: oturum kimliği girişte değişir.
		if (request.getSession(false) != null) {
			request.changeSessionId();
		}
		SecurityContext context = this.contextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
		this.contextHolder.setContext(context);
		this.contextRepository.saveContext(context, request, response);

		// Girişten sonra CSRF anahtarı yenilenir.
		CsrfToken csrf = this.csrfTokenRepository.generateToken(request);
		this.csrfTokenRepository.saveToken(csrf, request, response);

		return MeResponse.from(this.users.findById(user.id()).orElseThrow());
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(@AuthenticationPrincipal AuthenticatedUser user, HttpServletRequest request) {
		if (user != null) {
			this.audit.record(AuditAction.LOGOUT, user.id(), ClientIp.of(request), "USER", String.valueOf(user.id()),
					null);
		}
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		this.contextHolder.clearContext();
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/me")
	MeResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
		if (user == null) {
			throw new ApiException(ErrorCode.KIMLIK_DOGRULAMA_HATASI, "error.unauthenticated");
		}
		return MeResponse.from(this.users.findById(user.id()).orElseThrow());
	}

}
