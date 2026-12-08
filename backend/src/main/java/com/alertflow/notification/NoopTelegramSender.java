package com.alertflow.notification;

/** {@code TELEGRAM_BOT_TOKEN} boşken: Telegram kapalı, yalnızca e-posta gider (PRD 6.6). */
class NoopTelegramSender implements TelegramSender {

	@Override
	public boolean isConfigured() {
		return false;
	}

	@Override
	public long sendIncident(long chatId, String text, String ackToken) {
		throw new IllegalStateException("Telegram yapılandırılmadı");
	}

	@Override
	public void sendText(long chatId, String text) {
		throw new IllegalStateException("Telegram yapılandırılmadı");
	}

	@Override
	public void editText(long chatId, long messageId, String text) {
	}

	@Override
	public void removeButton(long chatId, long messageId) {
	}

	@Override
	public void answerCallback(String callbackQueryId, String text) {
	}

}
