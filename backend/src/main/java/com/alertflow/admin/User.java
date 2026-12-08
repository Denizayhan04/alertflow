package com.alertflow.admin;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/**
 * Panel kullanıcısı (EA: Kullanici). Tablo {@code app_user}, roller {@code user_role}.
 */
@Entity
@Table(name = "app_user")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "first_name", nullable = false, length = 60)
	private String firstName;

	@Column(name = "last_name", nullable = false, length = 60)
	private String lastName;

	@Column(nullable = false, length = 254)
	private String email;

	@Column(name = "password_hash", length = 100)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UserStatus status;

	@Column(name = "telegram_chat_id")
	private Long telegramChatId;

	@Column(name = "failed_login_count", nullable = false)
	private int failedLoginCount;

	@Column(name = "locked_until")
	private Instant lockedUntil;

	@Column(name = "kvkk_accepted_at")
	private Instant kvkkAcceptedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "deactivated_at")
	private Instant deactivatedAt;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "role", nullable = false, length = 30)
	private Set<Role> roles = EnumSet.noneOf(Role.class);

	protected User() {
	}

	public User(String firstName, String lastName, String email, UserStatus status, Set<Role> roles,
			Instant createdAt) {
		this.firstName = firstName;
		this.lastName = lastName;
		this.email = normalizeEmail(email);
		this.status = status;
		this.roles = EnumSet.copyOf(roles);
		this.createdAt = createdAt;
	}

	/** E-postalar {@code Locale.ROOT} ile küçük harfe çevrilir; Türkçe locale "I" → "ı" yapar (PRD 16). */
	public static String normalizeEmail(String email) {
		return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
	}

	public boolean isLockedAt(Instant now) {
		return this.lockedUntil != null && this.lockedUntil.isAfter(now);
	}

	/** Başarısız girişi sayar; eşiğe ulaşınca hesabı kilitler ve sayacı sıfırlar. Kilitlendiyse true döner. */
	boolean registerFailedLogin(Instant now, int maxFailures, java.time.Duration lockDuration) {
		this.failedLoginCount++;
		if (this.failedLoginCount >= maxFailures) {
			this.failedLoginCount = 0;
			this.lockedUntil = now.plus(lockDuration);
			return true;
		}
		return false;
	}

	void registerSuccessfulLogin() {
		this.failedLoginCount = 0;
		this.lockedUntil = null;
	}

	void update(String firstName, String lastName, String email, Set<Role> roles) {
		this.firstName = firstName;
		this.lastName = lastName;
		this.email = normalizeEmail(email);
		this.roles.clear();
		this.roles.addAll(roles);
	}

	void deactivate(Instant now) {
		this.status = UserStatus.DEACTIVATED;
		this.deactivatedAt = now;
	}

	void activate(String passwordHash, Instant now) {
		this.passwordHash = passwordHash;
		this.kvkkAcceptedAt = now;
		this.status = UserStatus.ACTIVE;
	}

	public String fullName() {
		return this.firstName + " " + this.lastName;
	}

	public boolean isActive() {
		return this.status == UserStatus.ACTIVE;
	}

	public boolean hasRole(Role role) {
		return this.roles.contains(role);
	}

	void setTelegramChatId(Long telegramChatId) {
		this.telegramChatId = telegramChatId;
	}

	void setPasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

	void setKvkkAcceptedAt(Instant kvkkAcceptedAt) {
		this.kvkkAcceptedAt = kvkkAcceptedAt;
	}

	public Long getId() {
		return this.id;
	}

	public String getFirstName() {
		return this.firstName;
	}

	public String getLastName() {
		return this.lastName;
	}

	public String getEmail() {
		return this.email;
	}

	public String getPasswordHash() {
		return this.passwordHash;
	}

	public UserStatus getStatus() {
		return this.status;
	}

	public Long getTelegramChatId() {
		return this.telegramChatId;
	}

	public int getFailedLoginCount() {
		return this.failedLoginCount;
	}

	public Instant getLockedUntil() {
		return this.lockedUntil;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Set<Role> getRoles() {
		return Set.copyOf(this.roles);
	}

}
