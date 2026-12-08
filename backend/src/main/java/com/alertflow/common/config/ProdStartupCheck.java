package com.alertflow.common.config;

import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Prod profilinde imza anahtarı olmadan uygulama açılmaz (SEC-6): üstlenme bağlantıları sahte imzaya açık kalırdı.
 * İlk yönetici değişkenleri yalnızca veritabanı boşken gerekir; o kontrol {@code InitialAdminInitializer}'da.
 */
@Component
@Profile("prod")
class ProdStartupCheck {

	static final int MIN_SECRET_BYTES = 32;

	ProdStartupCheck(AlertFlowProperties properties) {
		check(properties);
	}

	static void check(AlertFlowProperties properties) {
		String secret = properties.signingSecret();
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(
					"APP_SIGNING_SECRET tanımlı değil veya " + MIN_SECRET_BYTES + " bayttan kısa; prod'da zorunlu.");
		}
	}

}
