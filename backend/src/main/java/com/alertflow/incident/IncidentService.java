package com.alertflow.incident;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.ServiceStatus;
import com.alertflow.common.error.Messages;

/**
 * Alarmı olaya dönüştürme (UC-1, PRD 7.2) ve diğer paketlerin olay üzerinde yaptığı yükseltme güncellemeleri.
 */
@Service
public class IncidentService {

	private static final Logger log = LoggerFactory.getLogger(IncidentService.class);

	private final IncidentRepository incidents;

	private final AlertRepository alerts;

	private final TimelineRepository timeline;

	private final ServiceAdminService services;

	private final ApplicationEventPublisher events;

	private final Messages messages;

	private final Clock clock;

	IncidentService(IncidentRepository incidents, AlertRepository alerts, TimelineRepository timeline,
			ServiceAdminService services, ApplicationEventPublisher events, Messages messages, Clock clock) {
		this.incidents = incidents;
		this.alerts = alerts;
		this.timeline = timeline;
		this.services = services;
		this.events = events;
		this.messages = messages;
		this.clock = clock;
	}

	/** Ayrıştırılmış tek alarm. {@code rawJson} ham gövde (FR-4.2.4). */
	public record AlertInput(String fingerprint, String title, Severity severity, boolean firing, String rawJson) {
	}

	/**
	 * PRD 7.2 adım 4-6, tek transaction. Eşzamanlı açılışta {@code ux_incident_open_fingerprint} ihlali
	 * {@code DataIntegrityViolationException} olarak çağırana döner; çağıran yeni transaction'la tekrar dener.
	 */
	@Transactional
	public int ingest(MonitoredService service, AlertSource source, List<AlertInput> inputs) {
		Instant now = this.clock.instant();
		for (AlertInput in : inputs) {
			Optional<Incident> open = this.incidents.findOpen(service.getId(), in.fingerprint());
			Long incidentId = open.map(Incident::getId).orElse(null);
			if (in.firing()) {
				if (open.isPresent()) {
					Incident incident = open.get();
					incident.repeated();
					add(incident.getId(), TimelineType.ALERT_REPEATED,
							this.messages.get("timeline.alertRepeated", incident.getAlertCount()));
				}
				else {
					Incident incident = this.incidents.saveAndFlush(new Incident(this.incidents.nextNumber(),
							service.getId(), in.title(), in.severity(), in.fingerprint(), source, now));
					incidentId = incident.getId();
					add(incidentId, TimelineType.ALERT_RECEIVED,
							this.messages.get("timeline.alertReceived", this.messages.get("source." + source.name())));
					recomputeServiceStatus(service.getId());
					log.atInfo().addKeyValue("incidentId", incidentId).addKeyValue("at", now).log("alert.received");
					if (in.severity() != Severity.INFO) {
						this.events.publishEvent(new IncidentEvents.Opened(incidentId));
					}
				}
			}
			else if (open.isPresent()) {
				Incident incident = open.get();
				add(incident.getId(), TimelineType.ALERT_RESOLVED, this.messages.get("timeline.alertResolved"));
				if (incident.sourceResolved(now)) {
					this.events.publishEvent(new IncidentEvents.EscalationStopped(incident.getId()));
				}
			}
			this.alerts.save(new Alert(service.getId(), incidentId, source, in.firing(), in.severity(), in.fingerprint(),
					in.rawJson(), now));
		}
		return inputs.size();
	}

	@Transactional(readOnly = true)
	public Optional<Incident> find(long id) {
		return this.incidents.findById(id);
	}

	/** FR-4.7.7: {@code before} öncesinde kapanmış, üstlenilmiş ve rapor hatırlatması gitmemiş olaylar. */
	@Transactional(readOnly = true)
	public List<Incident> reportReminderCandidates(Instant before) {
		return this.incidents.findReportReminderCandidates(before);
	}

	@Transactional
	public void markReportReminderSent(long incidentId) {
		this.incidents.markReportReminderSent(incidentId);
	}

	/** Yükseltme adımı için satırı kilitleyerek okur (FR-4.4.6); çağıranın transaction'ı içinde. */
	@Transactional
	public Optional<Incident> lockForEscalation(long id) {
		return this.incidents.lockById(id);
	}

	@Transactional
	public void setPolicySnapshot(long incidentId, String json) {
		this.incidents.findById(incidentId).ifPresent(i -> i.setPolicySnapshot(json));
	}

	@Transactional
	public void setCurrentLevel(long incidentId, int level) {
		this.incidents.findById(incidentId).ifPresent(i -> i.setCurrentLevel(level));
	}

	/** PRD 6.5 markUnanswered: bayrak ve zaman çizelgesi; e-postayı çağıran gönderir. */
	@Transactional
	public void markUnanswered(long incidentId) {
		this.incidents.findById(incidentId).ifPresent(i -> {
			i.markUnanswered();
			add(incidentId, TimelineType.MARKED_UNANSWERED, this.messages.get("timeline.unanswered"));
		});
	}

	/** Durum sayfasına giden kamuya açık mesaj; iç not ve kullanıcı adı içermez (FR-4.9.6). */
	public record PublicUpdate(Instant at, IncidentStatus stage, String message) {
	}

	/** Durum sayfası için olay özeti: başlık yok, yalnızca servis, aşama, zamanlar ve kamuya açık mesajlar. */
	public record PublicIncident(long serviceId, IncidentStatus status, Instant openedAt, Instant resolvedAt,
			List<PublicUpdate> updates) {
	}

	/** FR-4.9.4: servislerin impact'i olan açık olayları. */
	@Transactional(readOnly = true)
	public List<PublicIncident> publicOngoing(java.util.Collection<Long> serviceIds) {
		return serviceIds.isEmpty() ? List.of() : toPublic(this.incidents.findOpenWithImpact(serviceIds));
	}

	/** FR-4.9.5: {@code since} sonrasında kapatılanlar. */
	@Transactional(readOnly = true)
	public List<PublicIncident> publicResolvedSince(java.util.Collection<Long> serviceIds, Instant since) {
		return serviceIds.isEmpty() ? List.of() : toPublic(this.incidents.findResolvedSince(serviceIds, since));
	}

	private List<PublicIncident> toPublic(List<Incident> list) {
		if (list.isEmpty()) {
			return List.of();
		}
		java.util.Map<Long, List<PublicUpdate>> updates = new java.util.HashMap<>();
		this.timeline.findByIncidentIdInAndPublicMessageIsNotNullOrderByOccurredAtDescIdDesc(
				list.stream().map(Incident::getId).toList())
			.forEach(e -> updates.computeIfAbsent(e.getIncidentId(), k -> new java.util.ArrayList<>())
				.add(new PublicUpdate(e.getOccurredAt(), e.getStage(), e.getPublicMessage())));
		return list.stream()
			.map(i -> new PublicIncident(i.getServiceId(), i.getStatus(), i.getOpenedAt(), i.getResolvedAt(),
					updates.getOrDefault(i.getId(), List.of())))
			.toList();
	}

	@Transactional
	public void addTimeline(long incidentId, TimelineType type, String description) {
		add(incidentId, type, description);
	}

	@Transactional(readOnly = true)
	public List<TimelineEntry> timeline(long incidentId) {
		return this.timeline.findByIncidentIdOrderByOccurredAtAscIdAsc(incidentId);
	}

	private void add(long incidentId, TimelineType type, String description) {
		this.timeline.save(new TimelineEntry(incidentId, this.clock.instant(), type, description));
	}

	/** BR-9 (PRD 6.3): açık olayların en ağır impact'i, yoksa OPERATIONAL. */
	void recomputeServiceStatus(long serviceId) {
		ServiceStatus status = this.incidents.openImpacts(serviceId)
			.stream()
			.max(Comparator.comparingInt(Enum::ordinal))
			.orElse(ServiceStatus.OPERATIONAL);
		this.services.setStatus(serviceId, status);
	}

}
