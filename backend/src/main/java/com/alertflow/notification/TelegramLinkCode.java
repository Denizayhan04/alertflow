package com.alertflow.notification;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Telegram bağlama kodu (FR-4.1.7, BR-16): kişi başına tek satır, SHA-256 özeti, 10 dk. */
@Entity
@Table(name = "telegram_link_code")
class TelegramLinkCode {

	@Id
	@Column(name = "user_id")
	private Long userId;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "code_hash", nullable = false, length = 64)
	private String codeHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	protected TelegramLinkCode() {
	}

	TelegramLinkCode(long userId, String codeHash, Instant expiresAt) {
		this.userId = userId;
		this.codeHash = codeHash;
		this.expiresAt = expiresAt;
	}

	Long getUserId() {
		return this.userId;
	}

}

interface TelegramLinkCodeRepository extends JpaRepository<TelegramLinkCode, Long> {

	@Query("select c from TelegramLinkCode c where c.codeHash = :codeHash and c.expiresAt > :now")
	java.util.List<TelegramLinkCode> findValid(String codeHash, Instant now);

	@Modifying
	@Query("delete from TelegramLinkCode c where c.userId = :userId")
	void deleteByUser(long userId);

}
