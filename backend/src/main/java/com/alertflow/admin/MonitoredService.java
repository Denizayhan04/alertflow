package com.alertflow.admin;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** İzlenen servis (EA: Servis). Spring'in {@code @Service}'iyle karışmasın diye adı MonitoredService. */
@Entity
@Table(name = "monitored_service")
public class MonitoredService {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 60)
	private String name;

	@Column(length = 500)
	private String description;

	@ManyToOne(fetch = FetchType.EAGER, optional = false)
	@JoinColumn(name = "team_id")
	private Team team;

	@Enumerated(EnumType.STRING)
	@Column(name = "integration_type", nullable = false, length = 20)
	private IntegrationType integrationType;

	@Column(name = "show_on_status_page", nullable = false)
	private boolean showOnStatusPage;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "key_hash", nullable = false, length = 64)
	private String keyHash;

	@Column(name = "key_hint", nullable = false, length = 12)
	private String keyHint;

	@Column(nullable = false)
	private boolean active = true;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private ServiceStatus status = ServiceStatus.OPERATIONAL;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected MonitoredService() {
	}

	MonitoredService(String name, String description, Team team, IntegrationType integrationType,
			boolean showOnStatusPage, String keyHash, String keyHint, Instant createdAt) {
		this.name = name;
		this.description = description;
		this.team = team;
		this.integrationType = integrationType;
		this.showOnStatusPage = showOnStatusPage;
		this.keyHash = keyHash;
		this.keyHint = keyHint;
		this.createdAt = createdAt;
	}

	void update(String name, String description, Team team, IntegrationType integrationType,
			boolean showOnStatusPage) {
		this.name = name;
		this.description = description;
		this.team = team;
		this.integrationType = integrationType;
		this.showOnStatusPage = showOnStatusPage;
	}

	void replaceKey(String keyHash, String keyHint) {
		this.keyHash = keyHash;
		this.keyHint = keyHint;
	}

	void setActive(boolean active) {
		this.active = active;
	}

	void setStatus(ServiceStatus status) {
		this.status = status;
	}

	public Long getId() {
		return this.id;
	}

	public String getName() {
		return this.name;
	}

	public String getDescription() {
		return this.description;
	}

	public Team getTeam() {
		return this.team;
	}

	public IntegrationType getIntegrationType() {
		return this.integrationType;
	}

	public boolean isShowOnStatusPage() {
		return this.showOnStatusPage;
	}

	public String getKeyHash() {
		return this.keyHash;
	}

	public String getKeyHint() {
		return this.keyHint;
	}

	public boolean isActive() {
		return this.active;
	}

	public ServiceStatus getStatus() {
		return this.status;
	}

}
