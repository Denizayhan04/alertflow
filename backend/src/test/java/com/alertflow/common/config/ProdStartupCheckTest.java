package com.alertflow.common.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdStartupCheckTest {

	private static AlertFlowProperties withSecret(String secret) {
		return new AlertFlowProperties(null, null, secret, false, null, null, null, null, null, null);
	}

	@Test
	@DisplayName("SEC-6 prod'da APP_SIGNING_SECRET yoksa veya 32 bayttan kısaysa uygulama açılmaz")
	void requiresSigningSecret() {
		assertThatThrownBy(() -> ProdStartupCheck.check(withSecret(null))).hasMessageContaining("APP_SIGNING_SECRET");
		assertThatThrownBy(() -> ProdStartupCheck.check(withSecret("kisa"))).hasMessageContaining("APP_SIGNING_SECRET");
		assertThatCode(() -> ProdStartupCheck.check(withSecret("x".repeat(32)))).doesNotThrowAnyException();
	}

}
