package com.alertflow.common.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Uygulamaya özgü ayarlar (PRD 12.2). Değerler ortam değişkenlerinden gelir (QA-10).
 */
@ConfigurationProperties(prefix = "alertflow")
public record AlertFlowProperties(
		String baseUrl,
		String mailFrom,
		String signingSecret,
		boolean docsPublic,
		InitialAdmin initialAdmin,
		Escalation escalation,
		Security security,
		Retention retention) {

	public record InitialAdmin(String email, String password) {
	}

	public record Escalation(int secondsPerMinute) {
	}

	public record Security(boolean cookieSecure, int loginRateLimitPerMinute, int maxFailedLogins,
			Duration lockDuration) {
	}

	public record Retention(int deactivatedUserDays, int auditDays, int loginDays, int rotationDays) {
	}

}
