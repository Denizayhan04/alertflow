package com.alertflow.notification;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/**
 * Telegram Bot API istemcisi (IF-5). Mesajlar düz metindir (parse_mode yok), kaçış gerekmez. Token URL'de
 * bulunduğundan hata mesajlarından çıkarılır; günlüğe ve veritabanına girmez.
 */
class TelegramBotApi implements TelegramSender {

	private static final Logger log = LoggerFactory.getLogger(TelegramBotApi.class);

	/** {@code getUpdates} 30 sn bekler; okuma süresi bundan uzun olmalı (PRD 16). */
	static final int POLL_TIMEOUT_SECONDS = 30;

	private final String token;

	/** Gönderim ve mesaj düzenleme. */
	private final RestClient client;

	/**
	 * Yalnızca long polling. Ayrı HTTP istemcisi (ayrı bağlantı): aynı istemcide gönderim, açık duran 30 sn'lik
	 * {@code getUpdates} isteğinin bitmesini bekliyordu.
	 */
	private final RestClient pollClient;

	private final String ackButtonLabel;

	TelegramBotApi(String token, String ackButtonLabel) {
		this.token = token;
		this.ackButtonLabel = ackButtonLabel;
		this.client = restClient(token, Duration.ofSeconds(15));
		this.pollClient = restClient(token, Duration.ofSeconds(POLL_TIMEOUT_SECONDS + 15));
	}

	private static RestClient restClient(String token, Duration readTimeout) {
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(readTimeout);
		return RestClient.builder()
			.baseUrl("https://api.telegram.org/bot" + token + "/")
			.requestFactory(factory)
			.build();
	}

	@Override
	public boolean isConfigured() {
		return true;
	}

	@Override
	public long sendIncident(long chatId, String text, String ackToken) {
		Map<String, Object> button = Map.of("text", this.ackButtonLabel, "callback_data", "ack:" + ackToken);
		JsonNode result = call("sendMessage", Map.of("chat_id", chatId, "text", text, "reply_markup",
				Map.of("inline_keyboard", List.of(List.of(button)))));
		return result.path("message_id").asLong();
	}

	@Override
	public void sendText(long chatId, String text) {
		call("sendMessage", Map.of("chat_id", chatId, "text", text));
	}

	@Override
	public void editText(long chatId, long messageId, String text) {
		quietly("editMessageText", Map.of("chat_id", chatId, "message_id", messageId, "text", text));
	}

	@Override
	public void removeButton(long chatId, long messageId) {
		quietly("editMessageReplyMarkup", Map.of("chat_id", chatId, "message_id", messageId, "reply_markup",
				Map.of("inline_keyboard", List.of())));
	}

	@Override
	public void answerCallback(String callbackQueryId, String text) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("callback_query_id", callbackQueryId);
		if (text != null && !text.isBlank()) {
			body.put("text", text);
		}
		quietly("answerCallbackQuery", body);
	}

	/** Long polling başlamadan önce (PRD 16): webhook tanımlıysa getUpdates 409 döner. */
	void deleteWebhook() {
		call(this.pollClient, "deleteWebhook", Map.of("drop_pending_updates", false));
	}

	/** Yalnızca mesaj ve düğme tıklamaları (PRD 16). */
	JsonNode getUpdates(long offset) {
		return call(this.pollClient, "getUpdates", Map.of("offset", offset, "timeout", POLL_TIMEOUT_SECONDS, "allowed_updates",
				List.of("message", "callback_query")));
	}

	private void quietly(String method, Map<String, Object> body) {
		try {
			call(method, body);
		}
		catch (RuntimeException ex) {
			// Ör. "message is not modified" veya silinmiş mesaj; bildirim akışını etkilemez.
			log.debug("Telegram {} başarısız: {}", method, ex.getMessage());
		}
	}

	private JsonNode call(String method, Map<String, Object> body) {
		return call(this.client, method, body);
	}

	private JsonNode call(RestClient restClient, String method, Map<String, Object> body) {
		try {
			JsonNode response = restClient.post()
				.uri(method)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(JsonNode.class);
			if (response == null || !response.path("ok").asBoolean()) {
				throw new TelegramException(method + ": " + (response == null ? "boş yanıt" : response.path("description").asString("")));
			}
			return response.path("result");
		}
		catch (RestClientException ex) {
			throw new TelegramException(method + ": " + sanitize(ex.getMessage()));
		}
	}

	private String sanitize(String message) {
		return message == null ? "bilinmeyen hata" : message.replace(this.token, "***");
	}

	/** Token içermeyen hata. */
	static class TelegramException extends RuntimeException {

		TelegramException(String message) {
			super(message);
		}

	}

}
