package com.alertflow.notification;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Bildirim kaydı (PRD 6.6). Unique (olay, kişi, kanal, amaç, kademe, deneme) çift gönderimi engeller (FR-4.3.5). */
@Entity
@Table(name = "notification")
class Notification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "incident_id", nullable = false)
	private long incidentId;

	@Column(name = "user_id", nullable = false)
	private long userId;

	@Column(nullable = false, length = 10)
	private String channel;

	@Column(nullable = false, length = 20)
	private String purpose;

	@Column(nullable = false)
	private int level;

	@Column(nullable = false)
	private int attempt;

	@Column(nullable = false, length = 10)
	private String status;

	@Column(length = 500)
	private String error;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "sent_at")
	private Instant sentAt;

	@Column(name = "telegram_message_id")
	private Long telegramMessageId;

	protected Notification() {
	}

	void sent(Instant at) {
		this.status = "SENT";
		this.sentAt = at;
		this.error = null;
	}

	/** Telegram: üstlenince güncellenecek mesajın kimliği (PRD 7.4). */
	void sentTelegram(Instant at, long messageId) {
		sent(at);
		this.telegramMessageId = messageId;
	}

	void failed(String error) {
		this.status = "FAILED";
		this.error = truncate(error);
	}

	/** İlk başarısızlık: yeniden deneme bekliyor, durum PENDING kalır. */
	void retryPending(String error) {
		this.error = truncate(error);
	}

	private static String truncate(String error) {
		String e = (error == null) ? "bilinmeyen hata" : error;
		return e.length() > 500 ? e.substring(0, 500) : e;
	}

	Long getId() {
		return this.id;
	}

	long getIncidentId() {
		return this.incidentId;
	}

	long getUserId() {
		return this.userId;
	}

	int getAttempt() {
		return this.attempt;
	}

	Long getTelegramMessageId() {
		return this.telegramMessageId;
	}

	int getLevel() {
		return this.level;
	}

	String getChannel() {
		return this.channel;
	}

	String getStatus() {
		return this.status;
	}

}
