package com.alertflow.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserCreatedEvent;
import com.alertflow.admin.UserStatus;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.common.error.Messages;
import com.alertflow.notification.MailService;

/** Hesap etkinleştirme (FR-4.14.2, FR-4.14.3, SEC-12, BR-16: 48 saat). */
@Service
class ActivationService {

	static final Duration VALIDITY = Duration.ofHours(48);

	private static final SecureRandom RANDOM = new SecureRandom();

	private final OneTimeTokenRepository tokens;

	private final UserAccountService users;

	private final PasswordEncoder passwordEncoder;

	private final MailService mail;

	private final Messages messages;

	private final Clock clock;

	ActivationService(OneTimeTokenRepository tokens, UserAccountService users, PasswordEncoder passwordEncoder,
			MailService mail, Messages messages, Clock clock) {
		this.tokens = tokens;
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.mail = mail;
		this.messages = messages;
		this.clock = clock;
	}

	@EventListener
	void onUserCreated(UserCreatedEvent event) {
		sendActivation(this.users.findById(event.userId()).orElseThrow());
	}

	/** 4.14-A2: "Bağlantıyı Yeniden Gönder". Yeni bağlantı eskilerini geçersiz kılar. */
	@Transactional
	public void resend(long userId) {
		User user = this.users.findById(userId).orElseThrow(ApiException::notFound);
		if (user.getStatus() != UserStatus.PENDING_ACTIVATION) {
			throw ApiException.conflict("activation.notPending");
		}
		sendActivation(user);
	}

	private void sendActivation(User user) {
		Instant now = this.clock.instant();
		this.tokens.invalidateAll(user.getId(), OneTimeToken.Purpose.ACTIVATION, now);
		String token = newToken();
		this.tokens.save(new OneTimeToken(user.getId(), OneTimeToken.Purpose.ACTIVATION,
				ServiceAdminService.sha256Hex(token), now.plus(VALIDITY), now));
		this.mail.send(user.getEmail(), this.messages.get("mail.activation.subject"), "activation",
				Map.of("firstName", user.getFirstName(), "link", this.mail.link("/etkinlestir?t=" + token)));
	}

	@Transactional(readOnly = true)
	public User check(String token) {
		return this.users.findById(usableToken(token).getUserId()).orElseThrow();
	}

	@Transactional
	public void activate(String token, String password, boolean kvkkAccepted) {
		if (!kvkkAccepted) {
			throw ApiException.field("kvkkAccepted", "activation.kvkkRequired");
		}
		if (!PasswordPolicy.isSatisfiedBy(password)) {
			throw ApiException.field("password", PasswordPolicy.MESSAGE_KEY);
		}
		OneTimeToken row = usableToken(token);
		row.markUsed(this.clock.instant());
		this.users.activate(row.getUserId(), this.passwordEncoder.encode(password));
	}

	private OneTimeToken usableToken(String token) {
		return this.tokens
			.findByTokenHashAndPurpose(ServiceAdminService.sha256Hex(token == null ? "" : token),
					OneTimeToken.Purpose.ACTIVATION)
			.filter(t -> t.isUsableAt(this.clock.instant()))
			.orElseThrow(() -> new ApiException(ErrorCode.SURESI_DOLDU, "activation.expired"));
	}

	private static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

}
