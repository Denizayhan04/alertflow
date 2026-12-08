package com.alertflow.notification;

import org.springframework.stereotype.Component;

/** 1c'ye kadar Telegram kapalı. */
@Component
class NoopTelegramSender implements TelegramSender {

	@Override
	public boolean isConfigured() {
		return false;
	}

	@Override
	public long send(long chatId, String text, String ackToken) {
		throw new UnsupportedOperationException("Telegram henüz yapılandırılmadı");
	}

}
