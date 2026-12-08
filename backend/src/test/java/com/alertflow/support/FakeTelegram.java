package com.alertflow.support;

import java.util.ArrayList;
import java.util.List;

import com.alertflow.notification.TelegramSender;

/** Testlerde Telegram Bot API yerine (PRD 13): gönderilenleri kaydeder, istenirse hata verir. */
public class FakeTelegram implements TelegramSender {

	public record Sent(long chatId, String text, String ackToken, long messageId) {
	}

	public record Edit(long chatId, long messageId, String text) {
	}

	private final List<Sent> sent = new ArrayList<>();

	private final List<Edit> edits = new ArrayList<>();

	private final List<Long> removedButtons = new ArrayList<>();

	private final List<String> answers = new ArrayList<>();

	private long nextMessageId = 100;

	private int failures;

	public synchronized void failNext(int n) {
		this.failures = n;
	}

	@Override
	public boolean isConfigured() {
		return true;
	}

	@Override
	public synchronized long sendIncident(long chatId, String text, String ackToken) {
		if (this.failures > 0) {
			this.failures--;
			throw new IllegalStateException("sahte Telegram hatası");
		}
		long id = this.nextMessageId++;
		this.sent.add(new Sent(chatId, text, ackToken, id));
		return id;
	}

	@Override
	public synchronized void sendText(long chatId, String text) {
		this.sent.add(new Sent(chatId, text, null, this.nextMessageId++));
	}

	@Override
	public synchronized void editText(long chatId, long messageId, String text) {
		this.edits.add(new Edit(chatId, messageId, text));
	}

	@Override
	public synchronized void removeButton(long chatId, long messageId) {
		this.removedButtons.add(messageId);
	}

	@Override
	public synchronized void answerCallback(String callbackQueryId, String text) {
		this.answers.add(text);
	}

	public synchronized List<Sent> to(long chatId) {
		return this.sent.stream().filter(s -> s.chatId() == chatId).toList();
	}

	public synchronized List<Edit> edits() {
		return List.copyOf(this.edits);
	}

	public synchronized List<Long> removedButtons() {
		return List.copyOf(this.removedButtons);
	}

	public synchronized List<String> answers() {
		return List.copyOf(this.answers);
	}

	public synchronized void clear() {
		this.sent.clear();
		this.edits.clear();
		this.removedButtons.clear();
		this.answers.clear();
		this.failures = 0;
	}

}
