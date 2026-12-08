package com.alertflow.notification;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.Messages;
import com.alertflow.incident.IncidentActionService;

/**
 * Bottan gelen güncellemeler (PRD 7.1, 7.4): {@code /start}, {@code /yardim}, {@code /ayril}, 6 haneli bağlama kodu
 * ve "Üstlen" düğmesi. Yalnızca özel sohbetlere yanıt verir.
 */
@Component
class TelegramUpdateHandler {

	private static final Logger log = LoggerFactory.getLogger(TelegramUpdateHandler.class);

	private static final Pattern CODE = Pattern.compile("\\d{6}");

	private final TelegramSender telegram;

	private final TelegramLinkService links;

	private final IncidentActionService incidents;

	private final Messages messages;

	TelegramUpdateHandler(TelegramSender telegram, TelegramLinkService links, IncidentActionService incidents,
			Messages messages) {
		this.telegram = telegram;
		this.links = links;
		this.incidents = incidents;
		this.messages = messages;
	}

	void handle(JsonNode update) {
		JsonNode callback = update.path("callback_query");
		if (callback.isObject()) {
			handleCallback(callback);
			return;
		}
		JsonNode message = update.path("message");
		if (!message.isObject() || !"private".equals(message.path("chat").path("type").asString(""))) {
			return;
		}
		long chatId = message.path("chat").path("id").asLong();
		String text = message.path("text").asString("").strip();
		String command = text.split("\\s+", 2)[0].toLowerCase(java.util.Locale.ROOT);
		String reply;
		if (command.equals("/start")) {
			reply = this.messages.get("telegram.welcome");
		}
		else if (command.equals("/ayril")) {
			reply = this.messages.get(this.links.unlinkChat(chatId) ? "telegram.unlinked" : "telegram.notLinked");
		}
		else if (CODE.matcher(text).matches()) {
			reply = this.messages.get(switch (this.links.consume(chatId, text)) {
				case LINKED -> "telegram.linked";
				case INVALID -> "telegram.invalidCode";
				case LOCKED -> "telegram.tooManyAttempts";
			});
		}
		else {
			reply = this.messages.get("telegram.help");
		}
		try {
			this.telegram.sendText(chatId, reply);
		}
		catch (RuntimeException ex) {
			log.warn("Telegram yanıtı gönderilemedi: {}", ex.getMessage());
		}
	}

	/** {@code ack:<token>}; gönderenin sohbet kimliği anahtar sahibininkiyle aynı olmalı (PRD 6.7). */
	private void handleCallback(JsonNode callback) {
		String id = callback.path("id").asString("");
		String data = callback.path("data").asString("");
		long fromId = callback.path("from").path("id").asLong();
		String answer = null;
		if (data.startsWith("ack:")) {
			try {
				this.incidents.acknowledgeByToken(data.substring(4), "TELEGRAM", fromId);
				answer = this.messages.get("telegram.ackDone");
			}
			catch (ApiException ex) {
				answer = this.messages.get(ex.messageKey(), ex.messageArgs());
			}
		}
		this.telegram.answerCallback(id, answer);
	}

}
