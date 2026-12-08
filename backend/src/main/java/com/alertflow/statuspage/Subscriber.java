package com.alertflow.statuspage;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Durum sayfası abonesi (PRD 5.1, 7.10). Bağlantılar için yalnızca SHA-256 özeti tutulur. */
@Entity
@Table(name = "subscriber")
class Subscriber {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 254, unique = true)
	private String email;

	@Column(name = "all_services", nullable = false)
	private boolean allServices;

	@Column(nullable = false)
	private boolean confirmed;

	/** Zaten onaylı aboneyse yeni seçim onaya kadar burada (4.10-A2). */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "pending_selection")
	private String pendingSelection;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "confirm_token_hash", length = 64)
	private String confirmTokenHash;

	@Column(name = "confirm_expires_at")
	private Instant confirmExpiresAt;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "unsubscribe_token_hash", nullable = false, length = 64, unique = true)
	private String unsubscribeTokenHash;

	@Column(name = "kvkk_accepted_at", nullable = false)
	private Instant kvkkAcceptedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "confirmed_at")
	private Instant confirmedAt;

	@ElementCollection
	@CollectionTable(name = "subscriber_service", joinColumns = @JoinColumn(name = "subscriber_id"))
	@Column(name = "service_id")
	private Set<Long> serviceIds = new HashSet<>();

	protected Subscriber() {
	}

	Subscriber(String email, String unsubscribeTokenHash, Instant now) {
		this.email = email;
		this.unsubscribeTokenHash = unsubscribeTokenHash;
		this.kvkkAcceptedAt = now;
		this.createdAt = now;
	}

	void select(boolean allServices, Set<Long> serviceIds) {
		this.allServices = allServices;
		this.serviceIds.clear();
		if (!allServices) {
			this.serviceIds.addAll(serviceIds);
		}
	}

	void newConfirmToken(String hash, Instant expiresAt, Instant now) {
		this.confirmTokenHash = hash;
		this.confirmExpiresAt = expiresAt;
		this.kvkkAcceptedAt = now;
	}

	void confirm(Instant now) {
		this.confirmed = true;
		this.confirmedAt = now;
		this.confirmTokenHash = null;
		this.confirmExpiresAt = null;
		this.pendingSelection = null;
	}

	boolean isConfirmTokenUsableAt(Instant now) {
		return this.confirmTokenHash != null && this.confirmExpiresAt != null && now.isBefore(this.confirmExpiresAt);
	}

	Long getId() {
		return this.id;
	}

	String getEmail() {
		return this.email;
	}

	boolean isConfirmed() {
		return this.confirmed;
	}

	Instant getCreatedAt() {
		return this.createdAt;
	}

	String getPendingSelection() {
		return this.pendingSelection;
	}

	void setPendingSelection(String pendingSelection) {
		this.pendingSelection = pendingSelection;
	}

}
