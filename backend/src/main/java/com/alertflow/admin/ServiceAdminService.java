package com.alertflow.admin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;

/** İzlenen Servisi Tanımla (UC-11, PRD 7.13). */
@Service
public class ServiceAdminService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final MonitoredServiceRepository services;

	private final TeamRepository teams;

	private final ApplicationEventPublisher events;

	private final AuditService audit;

	private final Clock clock;

	ServiceAdminService(MonitoredServiceRepository services, TeamRepository teams, ApplicationEventPublisher events,
			AuditService audit, Clock clock) {
		this.services = services;
		this.teams = teams;
		this.events = events;
		this.audit = audit;
		this.clock = clock;
	}

	public record ServiceCommand(String name, String description, long teamId, IntegrationType integrationType,
			boolean showOnStatusPage) {
	}

	/** Oluşturma ve anahtar yenileme sonucu: tam anahtar yalnızca bu yanıtta görünür (FR-4.13.3). */
	public record WithKey(MonitoredService service, String key) {
	}

	@Transactional(readOnly = true)
	public List<MonitoredService> list() {
		return this.services.findAllByOrderByNameAsc();
	}

	@Transactional(readOnly = true)
	public List<MonitoredService> listByTeam(long teamId) {
		return this.services.findByTeamIdOrderByNameAsc(teamId);
	}

	@Transactional(readOnly = true)
	public MonitoredService get(long id) {
		return this.services.findById(id).orElseThrow(ApiException::notFound);
	}

	/** FR-4.13.1, FR-4.13.2, FR-4.12.6 (varsayılan kural olay dinleyicisiyle atanır). */
	@Transactional
	public WithKey create(ServiceCommand cmd, long actorId) {
		String name = cmd.name().trim();
		if (this.services.existsByNameIgnoreCase(name)) {
			throw ApiException.field("name", "service.nameTaken");
		}
		Team team = this.teams.findById(cmd.teamId()).orElseThrow(() -> ApiException.field("teamId", "validation.required"));
		String key = newKey();
		MonitoredService service = this.services.save(new MonitoredService(name, blankToNull(cmd.description()), team,
				cmd.integrationType(), cmd.showOnStatusPage(), sha256Hex(key), key.substring(0, 7), this.clock.instant()));
		this.events.publishEvent(new ServiceLifecycleEvent(service.getId(), ServiceLifecycleEvent.Type.CREATED));
		this.audit.record(AuditAction.SERVICE_CHANGED, actorId, null, "SERVICE", service.getId().toString(),
				Map.of("op", "CREATE"));
		return new WithKey(service, key);
	}

	@Transactional
	public MonitoredService update(long id, ServiceCommand cmd, long actorId) {
		MonitoredService service = get(id);
		String name = cmd.name().trim();
		if (this.services.existsByNameIgnoreCaseAndIdNot(name, id)) {
			throw ApiException.field("name", "service.nameTaken");
		}
		Team team = this.teams.findById(cmd.teamId()).orElseThrow(() -> ApiException.field("teamId", "validation.required"));
		service.update(name, blankToNull(cmd.description()), team, cmd.integrationType(), cmd.showOnStatusPage());
		this.audit.record(AuditAction.SERVICE_CHANGED, actorId, null, "SERVICE", String.valueOf(id), Map.of("op", "UPDATE"));
		return service;
	}

	/** FR-4.13.4: yeni anahtar; eski anahtarın özeti silindiği için eski anahtarla gelen istek hemen reddedilir. */
	@Transactional
	public WithKey rotateKey(long id, long actorId) {
		MonitoredService service = get(id);
		String key = newKey();
		service.replaceKey(sha256Hex(key), key.substring(0, 7));
		this.audit.record(AuditAction.SERVICE_KEY_ROTATED, actorId, null, "SERVICE", String.valueOf(id), null);
		return new WithKey(service, key);
	}

	/** FR-4.13.7, 4.13-A3 */
	@Transactional
	public MonitoredService setActive(long id, boolean active, long actorId) {
		MonitoredService service = get(id);
		service.setActive(active);
		this.audit.record(AuditAction.SERVICE_CHANGED, actorId, null, "SERVICE", String.valueOf(id),
				Map.of("op", active ? "ACTIVATE" : "DEACTIVATE"));
		return service;
	}

	/** FR-4.13.6, BR-14: olayı olan servis silinemez, pasifleştirilebilir (4.13-A4). */
	@Transactional
	public void delete(long id, long actorId) {
		MonitoredService service = get(id);
		if (this.services.hasIncidents(id)) {
			throw ApiException.conflict("service.hasIncidents");
		}
		this.events.publishEvent(new ServiceLifecycleEvent(id, ServiceLifecycleEvent.Type.DELETING));
		this.services.delete(service);
		this.audit.record(AuditAction.SERVICE_CHANGED, actorId, null, "SERVICE", String.valueOf(id), Map.of("op", "DELETE"));
	}

	/** FR-4.13.2: 256 bit rastgele, {@code af_} + base64url (padding'siz). */
	static String newKey() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return "af_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** FR-4.13.3: veritabanında yalnızca SHA-256 hex özeti. */
	/** FR-4.2.3, FR-4.13.7: webhook anahtarının özetiyle aktif servisi bulur. */
	@Transactional(readOnly = true)
	public Optional<MonitoredService> findActiveByKey(String rawKey) {
		return this.services.findByKeyHashAndActiveTrue(sha256Hex(rawKey));
	}

	/** BR-9: incident paketinin hesapladığı servis durumu. */
	@Transactional
	public void setStatus(long serviceId, ServiceStatus status) {
		this.services.findById(serviceId).ifPresent(s -> s.setStatus(status));
	}

	public static String sha256Hex(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String blankToNull(String s) {
		return (s == null || s.isBlank()) ? null : s.trim();
	}

}
