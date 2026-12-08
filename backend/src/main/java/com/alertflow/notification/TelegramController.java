package com.alertflow.notification;

import java.time.OffsetDateTime;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.CurrentUserIdProvider;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.time.AppTime;

/** {@code /api/v1/me/telegram} (FR-4.1.7, FR-4.1.9). */
@RestController
@RequestMapping("/api/v1/me/telegram")
class TelegramController {

	private final TelegramLinkService links;

	private final TelegramSender telegram;

	private final AlertFlowProperties properties;

	private final CurrentUserIdProvider currentUser;

	TelegramController(TelegramLinkService links, TelegramSender telegram, AlertFlowProperties properties,
			CurrentUserIdProvider currentUser) {
		this.links = links;
		this.telegram = telegram;
		this.properties = properties;
		this.currentUser = currentUser;
	}

	record LinkCodeResponse(String code, OffsetDateTime expiresAt, String botUsername, String botLink) {
	}

	@PostMapping("/link-code")
	LinkCodeResponse linkCode() {
		if (!this.telegram.isConfigured()) {
			throw ApiException.conflict("telegram.notConfigured");
		}
		TelegramLinkService.LinkCode code = this.links.createCode(me());
		String username = this.properties.telegram().botUsername();
		String link = (username == null || username.isBlank()) ? null : "https://t.me/" + username;
		return new LinkCodeResponse(code.code(), AppTime.toApi(code.expiresAt()), username, link);
	}

	@DeleteMapping
	ResponseEntity<Void> unlink() {
		this.links.unlink(me());
		return ResponseEntity.noContent().build();
	}

	private long me() {
		return this.currentUser.currentUserId().orElseThrow();
	}

}
