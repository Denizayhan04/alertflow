package com.alertflow.notification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;

/** Telegram bağlama (PRD 7.1, FR-4.1.7-9). */
@Service
class TelegramLinkService {

	static final Duration VALIDITY = Duration.ofMinutes(10);

	static final int MAX_FAILURES = 5;

	enum Result {
		LINKED, INVALID, LOCKED
	}

	private final SecureRandom random = new SecureRandom();

	/** Sohbet başına hatalı deneme sayacı; 5. hatadan sonra 10 dk kilit (4.1-A1). */
	private final Cache<Long, Integer> failures = Caffeine.newBuilder().expireAfterWrite(VALIDITY).build();

	private final TelegramLinkCodeRepository codes;

	private final UserAccountService users;

	private final AuditService audit;

	private final Clock clock;

	TelegramLinkService(TelegramLinkCodeRepository codes, UserAccountService users, AuditService audit, Clock clock) {
		this.codes = codes;
		this.users = users;
		this.audit = audit;
		this.clock = clock;
	}

	record LinkCode(String code, Instant expiresAt) {
	}

	/** Yeni kod eskisini geçersiz kılar (kişi başına tek satır). */
	@Transactional
	LinkCode createCode(long userId) {
		String code = "%06d".formatted(this.random.nextInt(1_000_000));
		Instant expiresAt = this.clock.instant().plus(VALIDITY);
		this.codes.deleteByUser(userId);
		this.codes.flush();
		this.codes.save(new TelegramLinkCode(userId, hash(code), expiresAt));
		return new LinkCode(code, expiresAt);
	}

	@Transactional
	Result consume(long chatId, String code) {
		Integer failed = this.failures.getIfPresent(chatId);
		if (failed != null && failed >= MAX_FAILURES) {
			return Result.LOCKED;
		}
		List<TelegramLinkCode> valid = this.codes.findValid(hash(code), this.clock.instant());
		if (valid.isEmpty()) {
			this.failures.asMap().merge(chatId, 1, Integer::sum);
			return Result.INVALID;
		}
		long userId = valid.get(0).getUserId();
		this.users.linkTelegram(userId, chatId);
		this.codes.deleteByUser(userId);
		this.failures.invalidate(chatId);
		this.audit.record(AuditAction.TELEGRAM_LINKED, userId, null, "USER", String.valueOf(userId), null);
		return Result.LINKED;
	}

	@Transactional
	void unlink(long userId) {
		this.codes.deleteByUser(userId);
		if (this.users.unlinkTelegram(userId)) {
			this.audit.record(AuditAction.TELEGRAM_UNLINKED, userId, null, "USER", String.valueOf(userId), null);
		}
	}

	/** Botta {@code /ayril}. Döner: bağlı hesap var mıydı. */
	@Transactional
	boolean unlinkChat(long chatId) {
		List<Long> ids = this.users.unlinkTelegramChat(chatId);
		ids.forEach(id -> this.audit.record(AuditAction.TELEGRAM_UNLINKED, id, null, "USER", String.valueOf(id), null));
		return !ids.isEmpty();
	}

	private static String hash(String code) {
		try {
			return HexFormat.of()
				.formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
