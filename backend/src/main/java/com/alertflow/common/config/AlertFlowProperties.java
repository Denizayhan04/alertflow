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
		Notification notification,
		Security security,
		Retention retention) {

	public record InitialAdmin(String email, String password) {
	}

	public record Escalation(int secondsPerMinute) {
	}

	/** PRD 6.6: SMTP hatasında tek yeniden deneme gecikmesi (D12). */
	public record Notification(int smtpRetrySeconds) {
	}

	public record Security(boolean cookieSecure, int loginRateLimitPerMinute, int maxFailedLogins,
			Duration lockDuration) {
	}

	public record Retention(int deactivatedUserDays, int auditDays, int loginDays, int rotationDays) {
	}

}
