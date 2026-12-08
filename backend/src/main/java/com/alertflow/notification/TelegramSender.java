package com.alertflow.notification;

/**
 * Telegram gönderimi (PRD 6.6, IF-14). 1b'de yapılandırılmamış sayılır ve yalnızca e-posta gider; gerçek istemci 1c'de
 * bu arayüzün yerine takılır.
 */
public interface TelegramSender {

	/** {@code TELEGRAM_BOT_TOKEN} tanımlı mı. */
	boolean isConfigured();

	/** Mesajı "Üstlen" düğmesiyle gönderir, Telegram mesaj kimliğini döner. Hata durumunda istisna atar. */
	long send(long chatId, String text, String ackToken);

}
