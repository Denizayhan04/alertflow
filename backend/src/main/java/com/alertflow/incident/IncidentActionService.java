package com.alertflow.incident;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.ServiceStatus;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.common.error.Messages;
import com.alertflow.common.time.AppTime;

/**
 * Olay panosu ve detayı, Olayı Üstlen (UC-2, PRD 7.4), Olay Durumunu Güncelle (UC-3, 7.5) ve Olayı Kapat (UC-4, 7.6).
 * Üç üstlenme yolu (panel, e-posta bağlantısı, Telegram) {@link #acknowledge} içinde birleşir.
 */
@Service
public class IncidentActionService {

	/** FR-4.5.5: e-posta adresi veya 10 ve daha fazla ardışık rakam. İstemcide de aynı kural var. */
	private static final Pattern PERSONAL_DATA = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+|\\d{10,}");

	private static final Set<IncidentStatus> STAGES = Set.of(IncidentStatus.INVESTIGATING, IncidentStatus.IDENTIFIED,
			IncidentStatus.MONITORING);

	private static final Set<ServiceStatus> IMPACTS = Set.of(ServiceStatus.DEGRADED_PERFORMANCE,
			ServiceStatus.PARTIAL_OUTAGE, ServiceStatus.MAJOR_OUTAGE);

	private final IncidentRepository incidents;

	private final TimelineRepository timeline;

	private final IncidentService incidentService;

	private final AckTokenService ackTokens;

	private final ServiceAdminService services;

	private final UserAccountService users;

	private final AuditService audit;

	private final ApplicationEventPublisher events;

	private final JsonMapper json;

	private final Messages messages;

	private final Clock clock;

	IncidentActionService(IncidentRepository incidents, TimelineRepository timeline, IncidentService incidentService,
			AckTokenService ackTokens, ServiceAdminService services, UserAccountService users, AuditService audit,
			ApplicationEventPublisher events, JsonMapper json, Messages messages, Clock clock) {
		this.incidents = incidents;
		this.timeline = timeline;
		this.incidentService = incidentService;
		this.ackTokens = ackTokens;
		this.services = services;
		this.users = users;
		this.audit = audit;
		this.events = events;
		this.json = json;
		this.messages = messages;
		this.clock = clock;
	}

	// ---- Görünümler ----

	public record Permissions(boolean acknowledge, boolean update, boolean close) {
	}

	public record ListItem(long number, String displayNumber, String serviceName, String title, Severity severity,
			IncidentStatus status, boolean unanswered, OffsetDateTime openedAt, String acknowledgedBy,
			boolean canAcknowledge) {
	}

	public record PageResult<T>(List<T> items, int page, int size, long total) {
	}

	public record TimelineItem(OffsetDateTime at, TimelineType type, String description, IncidentStatus stage,
			String publicMessage) {
	}

	public record PublicMessage(String message, OffsetDateTime at) {
	}

	public record Detail(long number, String displayNumber, String title, Severity severity, IncidentStatus status,
			ServiceStatus impact, int alertCount, boolean unanswered, boolean escalationStopped, long serviceId,
			String serviceName, String teamName, Integer currentLevel, Integer levelCount, AlertSource source,
			OffsetDateTime openedAt, String acknowledgedBy, OffsetDateTime acknowledgedAt, Long acknowledgeSeconds,
			OffsetDateTime resolvedAt, Long resolveSeconds, String resolutionNote, PublicMessage lastPublicMessage,
			List<TimelineItem> timeline, Permissions permissions) {
	}

	/** Olay panosu (PRD 10.2): yalnızca açık olaylar; filtre all | triggered | acknowledged. */
	@Transactional(readOnly = true)
	public PageResult<ListItem> list(String filter, int page, int size, long viewerId) {
		List<IncidentStatus> statuses = switch (filter == null ? "all" : filter) {
			case "triggered" -> List.of(IncidentStatus.TRIGGERED);
			case "acknowledged" -> List.of(IncidentStatus.ACKNOWLEDGED, IncidentStatus.INVESTIGATING,
					IncidentStatus.IDENTIFIED, IncidentStatus.MONITORING);
			default -> List.of(IncidentStatus.TRIGGERED, IncidentStatus.ACKNOWLEDGED, IncidentStatus.INVESTIGATING,
					IncidentStatus.IDENTIFIED, IncidentStatus.MONITORING);
		};
		User viewer = this.users.findById(viewerId).orElseThrow();
		Page<Incident> result = this.incidents.findByStatuses(statuses,
				PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
		Map<Long, User> ackers = this.users
			.findByIds(result.stream().map(Incident::getAcknowledgedBy).filter(java.util.Objects::nonNull).toList());
		List<ListItem> items = result.stream()
			.map(i -> new ListItem(i.getNumber(), i.displayNumber(), this.services.get(i.getServiceId()).getName(),
					i.getTitle(), i.getSeverity(), i.getStatus(), i.isUnanswered(), AppTime.toApi(i.getOpenedAt()),
					i.getAcknowledgedBy() == null ? null : shortName(ackers.get(i.getAcknowledgedBy())),
					i.getStatus() == IncidentStatus.TRIGGERED && canAcknowledge(i, viewer)))
			.toList();
		return new PageResult<>(items, result.getNumber(), result.getSize(), result.getTotalElements());
	}

	@Transactional(readOnly = true)
	public Detail detail(long number, long viewerId) {
		Incident i = this.incidents.findByNumber(number).orElseThrow(ApiException::notFound);
		User viewer = this.users.findById(viewerId).orElseThrow();
		MonitoredService service = this.services.get(i.getServiceId());
		User acker = i.getAcknowledgedBy() == null ? null : this.users.findById(i.getAcknowledgedBy()).orElse(null);
		Integer levelCount = i.getPolicySnapshot() == null ? null
				: this.json.readTree(i.getPolicySnapshot()).path("levels").size();
		PublicMessage last = this.timeline.findFirstByIncidentIdAndPublicMessageIsNotNullOrderByIdDesc(i.getId())
			.map(e -> new PublicMessage(e.getPublicMessage(), AppTime.toApi(e.getOccurredAt())))
			.orElse(null);
		List<TimelineItem> items = this.timeline.findByIncidentIdOrderByOccurredAtAscIdAsc(i.getId())
			.stream()
			.map(e -> new TimelineItem(AppTime.toApi(e.getOccurredAt()), e.getType(), e.getDescription(), e.getStage(),
					e.getPublicMessage()))
			.toList();
		boolean manage = i.isInProgress() && canManage(i, viewer);
		Permissions permissions = new Permissions(
				i.getStatus() == IncidentStatus.TRIGGERED && canAcknowledge(i, viewer), manage, manage);
		return new Detail(i.getNumber(), i.displayNumber(), i.getTitle(), i.getSeverity(), i.getStatus(), i.getImpact(),
				i.getAlertCount(), i.isUnanswered(), i.isEscalationStopped(), service.getId(), service.getName(),
				service.getTeam() == null ? null : service.getTeam().getName(), i.getCurrentLevel(), levelCount,
				i.getSource(), AppTime.toApi(i.getOpenedAt()), acker == null ? null : acker.fullName(),
				AppTime.toApi(i.getAcknowledgedAt()), seconds(i.getOpenedAt(), i.getAcknowledgedAt()),
				AppTime.toApi(i.getResolvedAt()), seconds(i.getOpenedAt(), i.getResolvedAt()), i.getResolutionNote(),
				last, items, permissions);
	}

	/** Olay raporu için (PRD 7.7): detay ve yazma yetkisi (kapanmış olayda üstlenen kişi veya SUPERVISOR, BR-1). */
	public record ReportContext(long incidentId, Detail detail, boolean canWrite) {
	}

	@Transactional(readOnly = true)
	public ReportContext reportContext(long number, long viewerId) {
		Incident i = this.incidents.findByNumber(number).orElseThrow(ApiException::notFound);
		User viewer = this.users.findById(viewerId).orElseThrow();
		return new ReportContext(i.getId(), detail(number, viewerId),
				i.getStatus() == IncidentStatus.RESOLVED && canManage(i, viewer));
	}

	// ---- Olayı Üstlen ----

	public record AckInfo(long number, String displayNumber, String serviceName, String title, Severity severity,
			IncidentStatus status) {
	}

	/** Panelden üstlenme (4.4-A2). */
	@Transactional
	public void acknowledge(long number, long userId) {
		Incident incident = this.incidents.findByNumber(number).orElseThrow(ApiException::notFound);
		User user = this.users.findById(userId).orElseThrow();
		if (!canAcknowledge(incident, user)) {
			throw new ApiException(ErrorCode.YETKISIZ, "error.forbidden");
		}
		acknowledge(incident, user, "PANEL");
	}

	/**
	 * {@code GET /public/ack/{token}}: salt bilgi, hiçbir durumu değiştirmez (4.4-A1). Üstlenilemeyecek durumda
	 * {@link #acknowledgeByToken} ile aynı hatayı verir.
	 */
	@Transactional(readOnly = true)
	public AckInfo peek(String token) {
		AckToken row = this.ackTokens.find(token)
			.orElseThrow(() -> new ApiException(ErrorCode.BULUNAMADI, "incident.ackInvalid"));
		Incident incident = this.incidents.findById(row.getIncidentId()).orElseThrow(ApiException::notFound);
		if (incident.getStatus() == IncidentStatus.RESOLVED) {
			throw ApiException.conflict("incident.resolved");
		}
		if (this.ackTokens.isSpent(row)) {
			throw new ApiException(ErrorCode.SURESI_DOLDU, "incident.ackExpired");
		}
		if (incident.getStatus() != IncidentStatus.TRIGGERED) {
			throw alreadyAcknowledged(incident);
		}
		return new AckInfo(incident.getNumber(), incident.displayNumber(),
				this.services.get(incident.getServiceId()).getName(), incident.getTitle(), incident.getSeverity(),
				incident.getStatus());
	}

	/**
	 * E-posta bağlantısı ({@code via=EMAIL}) veya Telegram düğmesi ({@code via=TELEGRAM}) ile üstlenme (PRD 6.7).
	 * Telegram'da {@code telegramFromId} anahtar sahibinin sohbet kimliğiyle aynı olmalı. Başarılı ya da başarısız her
	 * kullanımda anahtar tükenir; bu yüzden iş kuralı hatası transaction'ı geri almaz.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public long acknowledgeByToken(String token, String via, Long telegramFromId) {
		AckToken row = this.ackTokens.find(token)
			.orElseThrow(() -> new ApiException(ErrorCode.BULUNAMADI, "incident.ackInvalid"));
		User user = this.users.findById(row.getUserId()).orElseThrow();
		if (telegramFromId != null && !telegramFromId.equals(user.getTelegramChatId())) {
			throw new ApiException(ErrorCode.YETKISIZ, "error.forbidden");
		}
		Incident incident = this.incidents.findById(row.getIncidentId()).orElseThrow(ApiException::notFound);
		if (incident.getStatus() == IncidentStatus.RESOLVED) {
			row.markUsed(this.clock.instant());
			throw ApiException.conflict("incident.resolved");
		}
		if (this.ackTokens.isSpent(row)) {
			throw new ApiException(ErrorCode.SURESI_DOLDU, "incident.ackExpired");
		}
		row.markUsed(this.clock.instant());
		if (!user.isActive()) {
			throw new ApiException(ErrorCode.YETKISIZ, "error.forbidden");
		}
		acknowledge(incident, user, via);
		return incident.getNumber();
	}

	/** Tek giriş noktası: koşullu güncelleme ile yarışı çözer (FR-4.4.4-6, FR-4.4.9, PRD 16). */
	private void acknowledge(Incident incident, User user, String via) {
		Instant now = this.clock.instant();
		if (this.incidents.acknowledge(incident.getId(), user.getId(), now) == 0) {
			Incident current = this.incidents.findById(incident.getId()).orElseThrow();
			if (current.getStatus() == IncidentStatus.RESOLVED) {
				throw ApiException.conflict("incident.resolved");
			}
			throw alreadyAcknowledged(current);
		}
		this.timeline.save(new TimelineEntry(incident.getId(), now, TimelineType.ACKNOWLEDGED,
				this.messages.get("timeline.acknowledged", user.fullName(), this.messages.get("via." + via)),
				user.getId(), IncidentStatus.ACKNOWLEDGED, null));
		this.audit.record(AuditAction.INCIDENT_ACKNOWLEDGED, user.getId(), null, "INCIDENT", incident.displayNumber(),
				Map.of("via", via));
		this.events.publishEvent(new IncidentEvents.EscalationStopped(incident.getId()));
		this.events.publishEvent(new IncidentEvents.Acknowledged(incident.getId(), user.getId(), via));
	}

	private ApiException alreadyAcknowledged(Incident incident) {
		User acker = incident.getAcknowledgedBy() == null ? null
				: this.users.findById(incident.getAcknowledgedBy()).orElse(null);
		String name = shortName(acker);
		Map<String, Object> detail = new LinkedHashMap<>();
		detail.put("acknowledgedBy", name);
		detail.put("acknowledgedAt", AppTime.toApi(incident.getAcknowledgedAt()));
		return new ApiException(ErrorCode.DURUM_CATISMASI, "incident.alreadyAcknowledged", Map.of(), detail,
				incident.displayNumber(), name, AppTime.clock(incident.getAcknowledgedAt()));
	}

	// ---- Olay Durumunu Güncelle ----

	public record UpdateCommand(IncidentStatus stage, ServiceStatus impact, String internalNote, String publicMessage,
			boolean personalDataConfirmed) {
	}

	public record Preview(IncidentStatus stage, String publicMessage, boolean personalDataWarning) {
	}

	/** FR-4.5.4, FR-4.5.5: önizleme; hiçbir şey kaydetmez. */
	@Transactional(readOnly = true)
	public Preview preview(long number, long userId, UpdateCommand command) {
		validate(command);
		Incident incident = this.incidents.findByNumber(number).orElseThrow(ApiException::notFound);
		checkManageable(incident, this.users.findById(userId).orElseThrow());
		String message = blankToNull(command.publicMessage());
		return new Preview(command.stage(), message, message != null && containsPersonalData(message));
	}

	@Transactional
	public void update(long number, long userId, UpdateCommand command) {
		validate(command);
		Incident incident = this.incidents.lockByNumber(number).orElseThrow(ApiException::notFound);
		User user = this.users.findById(userId).orElseThrow();
		checkManageable(incident, user);
		String message = blankToNull(command.publicMessage());
		if (message != null && containsPersonalData(message) && !command.personalDataConfirmed()) {
			throw ApiException.field("publicMessage", "incident.personalData");
		}
		Instant now = this.clock.instant();
		ServiceStatus oldImpact = incident.getImpact();
		incident.update(command.stage(), command.impact());
		this.timeline.save(new TimelineEntry(incident.getId(), now, TimelineType.STAGE_CHANGED,
				this.messages.get("timeline.stageChanged", user.fullName(),
						this.messages.get("status." + command.stage().name()), command.internalNote().strip()),
				user.getId(), command.stage(), message));
		if (command.impact() != null && command.impact() != oldImpact) {
			this.timeline.save(new TimelineEntry(incident.getId(), now, TimelineType.IMPACT_CHANGED,
					this.messages.get("timeline.impactChanged", this.messages.get("impactLabel." + command.impact().name())),
					user.getId(), null, null));
			this.incidentService.recomputeServiceStatus(incident.getServiceId());
		}
		if (message != null) {
			this.events.publishEvent(
					new IncidentEvents.PublicMessagePublished(incident.getServiceId(), command.stage(), message, now));
		}
		this.audit.record(AuditAction.INCIDENT_UPDATED, user.getId(), null, "INCIDENT", incident.displayNumber(),
				Map.of("stage", command.stage().name()));
	}

	// ---- Olayı Kapat ----

	public record CloseCommand(String resolutionNote, String closingMessage) {
	}

	@Transactional
	public void close(long number, long userId, CloseCommand command) {
		String note = command.resolutionNote() == null ? "" : command.resolutionNote().strip();
		if (note.length() < 10 || note.length() > 2000) {
			throw ApiException.field("resolutionNote", "incident.resolutionNote");
		}
		String closing = blankToNull(command.closingMessage());
		if (closing == null) {
			closing = this.messages.get("incident.defaultClosingMessage");
		}
		if (closing.length() > 500) {
			throw ApiException.field("closingMessage", "incident.publicMessage");
		}
		Incident incident = this.incidents.lockByNumber(number).orElseThrow(ApiException::notFound);
		User user = this.users.findById(userId).orElseThrow();
		if (incident.getStatus() == IncidentStatus.RESOLVED && canManage(incident, user)) {
			throw ApiException.conflict("incident.resolved");
		}
		checkManageable(incident, user);
		Instant now = this.clock.instant();
		incident.resolve(user.getId(), note, now);
		this.timeline.save(new TimelineEntry(incident.getId(), now, TimelineType.RESOLVED,
				this.messages.get("timeline.resolved", user.fullName(), note), user.getId(), IncidentStatus.RESOLVED,
				closing));
		this.incidentService.recomputeServiceStatus(incident.getServiceId());
		this.events.publishEvent(new IncidentEvents.EscalationStopped(incident.getId()));
		this.events.publishEvent(new IncidentEvents.PublicMessagePublished(incident.getServiceId(),
				IncidentStatus.RESOLVED, closing, now));
		this.audit.record(AuditAction.INCIDENT_RESOLVED, user.getId(), null, "INCIDENT", incident.displayNumber(),
				null);
	}

	// ---- Yetki ----

	/**
	 * FR-4.4.8, BR-2: SUPERVISOR; bu olay için bildirim almış kişi; servisin ekibindeki Nöbetçi Mühendis. Yalnızca
	 * SYSTEM_ADMIN rolü olan üstlenemez.
	 */
	private boolean canAcknowledge(Incident incident, User user) {
		Set<Role> roles = user.getRoles();
		if (!user.isActive() || roles.isEmpty() || roles.equals(Set.of(Role.SYSTEM_ADMIN))) {
			return false;
		}
		if (roles.contains(Role.SUPERVISOR) || this.ackTokens.receivedNotification(incident.getId(), user.getId())) {
			return true;
		}
		MonitoredService service = this.services.get(incident.getServiceId());
		return roles.contains(Role.ON_CALL_ENGINEER) && service.getTeam() != null
				&& service.getTeam().getMembers().stream().anyMatch(m -> m.getId().equals(user.getId()));
	}

	/** FR-4.5.2, FR-4.6.2: olayı üstlenen kişi veya SUPERVISOR. */
	private boolean canManage(Incident incident, User user) {
		return user.isActive() && (user.hasRole(Role.SUPERVISOR) || user.getId().equals(incident.getAcknowledgedBy()));
	}

	private void checkManageable(Incident incident, User user) {
		if (incident.getStatus() == IncidentStatus.TRIGGERED) {
			if (!user.hasRole(Role.SUPERVISOR) && !canAcknowledge(incident, user)) {
				throw new ApiException(ErrorCode.YETKISIZ, "error.forbidden");
			}
			throw ApiException.conflict("incident.notAcknowledged");
		}
		if (!canManage(incident, user)) {
			throw new ApiException(ErrorCode.YETKISIZ, "error.forbidden");
		}
		if (incident.getStatus() == IncidentStatus.RESOLVED) {
			throw ApiException.conflict("incident.resolvedMeanwhile");
		}
	}

	private void validate(UpdateCommand command) {
		Map<String, String> fields = new LinkedHashMap<>();
		if (command.stage() == null || !STAGES.contains(command.stage())) {
			fields.put("stage", "incident.stage");
		}
		if (command.impact() != null && !IMPACTS.contains(command.impact())) {
			fields.put("impact", "incident.impact");
		}
		String note = command.internalNote() == null ? "" : command.internalNote().strip();
		if (note.isEmpty() || note.length() > 2000) {
			fields.put("internalNote", "incident.internalNote");
		}
		if (command.publicMessage() != null && command.publicMessage().strip().length() > 500) {
			fields.put("publicMessage", "incident.publicMessage");
		}
		if (!fields.isEmpty()) {
			throw new ApiException(ErrorCode.DOGRULAMA_HATASI, "error.validation", fields, null);
		}
	}

	static boolean containsPersonalData(String text) {
		return PERSONAL_DATA.matcher(text).find();
	}

	private static String blankToNull(String text) {
		return (text == null || text.isBlank()) ? null : text.strip();
	}

	private static Long seconds(Instant from, Instant to) {
		return (from == null || to == null) ? null : Duration.between(from, to).toSeconds();
	}

	/** "Ayşe Y." (4.4-A3). */
	static String shortName(User user) {
		if (user == null) {
			return "";
		}
		String last = user.getLastName();
		return user.getFirstName() + (last == null || last.isEmpty() ? "" : " " + last.charAt(0) + ".");
	}

}
