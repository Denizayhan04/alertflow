package com.alertflow.notification;

/**
 * Telegram gönderimi (IF-5, IF-14). Token yoksa {@link NoopTelegramSender}; testlerde sahte uygulama.
 */
public interface TelegramSender {

	/** {@code TELEGRAM_BOT_TOKEN} tanımlı mı (PRD 6.6). */
	boolean isConfigured();

	/** Olay mesajını tek "Üstlen" düğmesiyle ({@code ack:<token>}) gönderir, mesaj kimliğini döner. Hatada istisna. */
	long sendIncident(long chatId, String text, String ackToken);

	/** Düz metin (bot yanıtları ve üstlenme bilgisi). Hatada istisna. */
	void sendText(long chatId, String text);

	/** Mesaj metnini değiştirir; düğme kalkar. Hata yutulur. */
	void editText(long chatId, long messageId, String text);

	/** Mesajdaki "Üstlen" düğmesini kaldırır. Hata yutulur. */
	void removeButton(long chatId, long messageId);

	/** Her callback'e yanıt (PRD 16). {@code text} boş olabilir. Hata yutulur. */
	void answerCallback(String callbackQueryId, String text);

}
