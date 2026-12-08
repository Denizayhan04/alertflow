package com.alertflow.incident;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.common.config.AlertFlowProperties;

/**
 * Üstlenme anahtarı (PRD 6.7): {@code base64url(uuid) + "." + base64url(HMAC-SHA256(...)[0..16])}, 45 karakter,
 * 60 dk geçerli. Telegram {@code callback_data} sınırı (64 bayt) için uzatılmamalı.
 */
@Service
public class AckTokenService {

	static final Duration VALIDITY = Duration.ofMinutes(60);

	private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

	private final AckTokenRepository tokens;

	private final AlertFlowProperties properties;

	private final Clock clock;

	AckTokenService(AckTokenRepository tokens, AlertFlowProperties properties, Clock clock) {
		this.tokens = tokens;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public String issue(long incidentId, long userId) {
		UUID id = UUID.randomUUID();
		Instant expiresAt = this.clock.instant().plus(VALIDITY);
		this.tokens.save(new AckToken(id, incidentId, userId, expiresAt));
		return format(id, incidentId, userId, expiresAt);
	}

	String format(UUID id, long incidentId, long userId, Instant expiresAt) {
		ByteBuffer bytes = ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
		String payload = id + "|" + incidentId + "|" + userId + "|" + expiresAt.getEpochSecond();
		return B64.encodeToString(bytes.array()) + "." + B64.encodeToString(Arrays.copyOf(hmac(payload), 16));
	}

	private byte[] hmac(String payload) {
		String secret = this.properties.signingSecret();
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException("APP_SIGNING_SECRET tanımlı değil");
		}
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
