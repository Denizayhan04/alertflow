package com.alertflow.incident;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.alertflow.common.config.AlertFlowProperties;

import static org.assertj.core.api.Assertions.assertThat;

class AckTokenFormatTest {

	private final AckTokenService service = new AckTokenService(null,
			new AlertFlowProperties(null, null, "test-imza", false, null, null, null, null, null, null), Clock.systemUTC());

	@Test
	@DisplayName("PRD 6.7 SEC-6 üstlenme anahtarı 45 karakter, base64url; Telegram callback_data 64 baytı aşmaz; imza veriye bağlı")
	void format() {
		UUID id = UUID.fromString("0b2f6c1e-8d4a-4f5b-9c7e-2a1d3e4f5a6b");
		Instant expires = Instant.parse("2026-12-21T01:00:00Z");
		String token = this.service.format(id, 142, 7, expires);

		assertThat(token).hasSize(45).matches("[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}");
		assertThat(("ack:" + token).getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSizeLessThanOrEqualTo(64);
		assertThat(this.service.format(id, 142, 7, expires)).isEqualTo(token);
		assertThat(this.service.format(id, 142, 8, expires)).isNotEqualTo(token);
		assertThat(this.service.format(id, 142, 7, expires.plusSeconds(1))).isNotEqualTo(token);
	}

}
