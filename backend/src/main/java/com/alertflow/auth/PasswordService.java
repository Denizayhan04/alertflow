package com.alertflow.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserStatus;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.common.error.Messages;
import com.alertflow.notification.MailService;

/** Parola sıfırlama (FR-4.1.4, FR-4.1.5, BR-16: 30 dk) ve Hesabım'dan parola değiştirme (PRD 7.16, FR-4.14.3). */
@Service
class PasswordService {

	static final Duration RESET_VALIDITY = Duration.ofMinutes(30);

	private static final SecureRandom RANDOM = new SecureRandom();

	private final OneTimeTokenRepository tokens;

	private final UserAccountService users;

	private final PasswordEncoder passwordEncoder;

	private final MailService mail;

	private final Messages messages;

	private final Clock clock;

	PasswordService(OneTimeTokenRepository tokens, UserAccountService users, PasswordEncoder passwordEncoder,
			MailService mail, Messages messages, Clock clock) {
		this.tokens = tokens;
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.mail = mail;
		this.messages = messages;
		this.clock = clock;
	}

	/** Adres kayıtlı olsun olmasın çağıran aynı yanıtı verir (FR-4.1.5); e-posta yalnızca aktif kullanıcıya gider. */
	@Transactional
	public void requestReset(String email) {
		if (email == null || email.isBlank()) {
			return;
		}
		this.users.findByEmail(email.strip().toLowerCase(Locale.ROOT))
			.filter(u -> u.getStatus() == UserStatus.ACTIVE)
			.ifPresent(this::sendReset);
	}

	private void sendReset(User user) {
		Instant now = this.clock.instant();
		this.tokens.invalidateAll(user.getId(), OneTimeToken.Purpose.PASSWORD_RESET, now);
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		this.tokens.save(new OneTimeToken(user.getId(), OneTimeToken.Purpose.PASSWORD_RESET,
				ServiceAdminService.sha256Hex(token), now.plus(RESET_VALIDITY), now));
		this.mail.send(user.getEmail(), this.messages.get("mail.passwordReset.subject"), "password-reset",
				Map.of("firstName", user.getFirstName(), "link", this.mail.link("/parola-sifirla?t=" + token)));
	}

	@Transactional
	public void confirmReset(String token, String password) {
		if (!PasswordPolicy.isSatisfiedBy(password)) {
			throw ApiException.field("password", PasswordPolicy.MESSAGE_KEY);
		}
		Instant now = this.clock.instant();
		OneTimeToken row = this.tokens
			.findByTokenHashAndPurpose(ServiceAdminService.sha256Hex(token == null ? "" : token),
					OneTimeToken.Purpose.PASSWORD_RESET)
			.filter(t -> t.isUsableAt(now))
			.orElseThrow(() -> new ApiException(ErrorCode.SURESI_DOLDU, "passwordReset.expired"));
		row.markUsed(now);
		this.users.changePassword(row.getUserId(), this.passwordEncoder.encode(password));
	}

	@Transactional
	public void change(long userId, String currentPassword, String newPassword) {
		User user = this.users.findById(userId).orElseThrow(ApiException::notFound);
		if (currentPassword == null || user.getPasswordHash() == null
				|| !this.passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			throw ApiException.field("currentPassword", "password.currentWrong");
		}
		if (!PasswordPolicy.isSatisfiedBy(newPassword)) {
			throw ApiException.field("newPassword", PasswordPolicy.MESSAGE_KEY);
		}
		this.users.changePassword(userId, this.passwordEncoder.encode(newPassword));
	}

}
