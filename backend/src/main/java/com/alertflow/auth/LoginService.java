package com.alertflow.auth;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserStatus;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;

/**
 * E-posta ve parolayla giriş (FR-4.1.1), hesap kilitleme (FR-4.1.2), giriş denetim izi (SEC-9).
 */
@Service
class LoginService {

	private final UserAccountService users;

	private final PasswordEncoder passwordEncoder;

	private final AuditService audit;

	private final LoginRateLimiter rateLimiter;

	private final AlertFlowProperties.Security settings;

	private final Clock clock;

	/** Kayıtlı olmayan e-postada da BCrypt karşılaştırması yapılır; yanıt süresi hesabın varlığını ele vermez. */
	private final String dummyHash;

	LoginService(UserAccountService users, PasswordEncoder passwordEncoder, AuditService audit,
			LoginRateLimiter rateLimiter, AlertFlowProperties properties, Clock clock) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.audit = audit;
		this.rateLimiter = rateLimiter;
		this.settings = properties.security();
		this.clock = clock;
		this.dummyHash = passwordEncoder.encode("alertflow-dummy-password-0");
	}

	AuthenticatedUser login(String email, String password, String ip) {
		if (!this.rateLimiter.tryAcquire(ip)) {
			throw new ApiException(ErrorCode.ISTEK_SINIRI, "error.rateLimit");
		}
		Optional<User> found = this.users.findByEmail(email);
		if (found.isEmpty()) {
			this.passwordEncoder.matches(password, this.dummyHash);
			this.audit.record(AuditAction.LOGIN_FAILED, null, ip, "USER", null, Map.of("reason", "UNKNOWN_EMAIL"));
			throw failed();
		}
		User user = found.get();
		if (user.isLockedAt(this.clock.instant())) {
			this.audit.record(AuditAction.LOGIN_FAILED, user.getId(), ip, "USER", user.getId().toString(),
					Map.of("reason", "LOCKED"));
			throw locked();
		}
		boolean passwordOk = user.getPasswordHash() != null
				&& this.passwordEncoder.matches(password, user.getPasswordHash());
		if (!passwordOk) {
			this.passwordEncoder.matches(password, this.dummyHash);
			boolean nowLocked = this.users.recordFailedLogin(user.getId(), this.settings.maxFailedLogins(),
					this.settings.lockDuration());
			this.audit.record(AuditAction.LOGIN_FAILED, user.getId(), ip, "USER", user.getId().toString(),
					Map.of("reason", "BAD_PASSWORD"));
			if (nowLocked) {
				this.audit.record(AuditAction.ACCOUNT_LOCKED, user.getId(), ip, "USER", user.getId().toString(), null);
				throw locked();
			}
			throw failed();
		}
		if (user.getStatus() != UserStatus.ACTIVE) {
			this.audit.record(AuditAction.LOGIN_FAILED, user.getId(), ip, "USER", user.getId().toString(),
					Map.of("reason", "STATUS_" + user.getStatus()));
			throw failed();
		}
		this.users.recordSuccessfulLogin(user.getId());
		this.audit.record(AuditAction.LOGIN_SUCCESS, user.getId(), ip, "USER", user.getId().toString(), null);
		return AuthenticatedUser.from(user);
	}

	private static ApiException failed() {
		return new ApiException(ErrorCode.KIMLIK_DOGRULAMA_HATASI, "auth.login.failed");
	}

	private static ApiException locked() {
		return new ApiException(ErrorCode.HESAP_KILITLI, "auth.login.locked");
	}

}
