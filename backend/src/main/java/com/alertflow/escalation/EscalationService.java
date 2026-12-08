package com.alertflow.escalation;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.Messages;
import com.alertflow.incident.Incident;
import com.alertflow.incident.IncidentEvents;
import com.alertflow.incident.IncidentService;
import com.alertflow.incident.TimelineType;
import com.alertflow.notification.NotificationService;
import com.alertflow.oncall.OnCallService;

/** Yükseltme durum makinesi (PRD 6.5, FR-4.3.x). */
@Service
public class EscalationService {

	private static final Logger log = LoggerFactory.getLogger(EscalationService.class);

	private final IncidentService incidents;

	private final PolicyService policies;

	private final ServiceAdminService services;

	private final OnCallService onCall;

	private final UserAccountService users;

	private final NotificationService notifications;

	private final EscalationScheduler scheduler;

	private final JsonMapper json;

	private final Messages messages;

	private final Clock clock;

	private final TransactionTemplate tx;

	private final int secondsPerMinute;

	EscalationService(IncidentService incidents, PolicyService policies, ServiceAdminService services,
			OnCallService onCall, UserAccountService users, NotificationService notifications,
			EscalationScheduler scheduler, JsonMapper json, Messages messages, Clock clock,
			PlatformTransactionManager transactionManager, AlertFlowProperties properties) {
		this.incidents = incidents;
		this.policies = policies;
		this.services = services;
		this.onCall = onCall;
		this.users = users;
		this.notifications = notifications;
		this.scheduler = scheduler;
		this.json = json;
		this.messages = messages;
		this.clock = clock;
		this.tx = new TransactionTemplate(transactionManager);
		this.secondsPerMinute = properties.escalation().secondsPerMinute();
	}

	/** Olay kaydıyla aynı transaction: kural kopyası ve Kademe 1 işi (FR-4.3.11, PRD 16). */
	@EventListener
	void onOpened(IncidentEvents.Opened event) {
		Incident incident = this.incidents.find(event.incidentId()).orElseThrow();
		PolicySnapshot snapshot = PolicySnapshot.of(this.policies.get(incident.getServiceId()));
		this.incidents.setPolicySnapshot(incident.getId(), this.json.writeValueAsString(snapshot));
		this.scheduler.scheduleLevel(incident.getId(), 1, 0, 0);
	}

	@EventListener
	void onEscalationStopped(IncidentEvents.EscalationStopped event) {
		this.scheduler.cancel(event.incidentId());
	}

	void runLevel(long incidentId, int level, int attempt) {
		List<Long> pending = this.tx.execute(status -> prepareLevel(incidentId, level, attempt));
		if (pending != null && !pending.isEmpty()) {
			this.notifications.deliver(pending);
		}
	}

	/** Transaction içinde: alıcılar, PENDING bildirimler, zaman çizelgesi ve sonraki iş. Gönderim çağıranda. */
	private List<Long> prepareLevel(long incidentId, int level, int attempt) {
		Incident incident = this.incidents.lockForEscalation(incidentId).orElse(null);
		if (incident == null || !incident.isEscalating() || incident.getPolicySnapshot() == null) {
			return List.of();
		}
		PolicySnapshot snapshot = this.json.readValue(incident.getPolicySnapshot(), PolicySnapshot.class);
		int last = snapshot.levels().size();
		MonitoredService service = this.services.get(incident.getServiceId());
		Set<Long> recipients = recipients(snapshot, level, service);

		if (recipients.isEmpty()) {
			if (level == 1) {
				this.incidents.addTimeline(incidentId, TimelineType.LEVEL_SKIPPED,
						this.messages.get("timeline.levelSkippedNoOnCall"));
				this.notifications.notifyAdmins(incident, "mail.admin.gap.subject",
						this.messages.get("mail.admin.gap.body", service.getTeam().getName()));
			}
			else {
				this.incidents.addTimeline(incidentId, TimelineType.LEVEL_SKIPPED,
						this.messages.get("timeline.levelSkippedNoTarget", level));
				this.notifications.notifyAdmins(incident, "mail.admin.noTarget.subject",
						this.messages.get("mail.admin.noTarget.body", level));
			}
			if (level < last) {
				this.scheduler.scheduleLevel(incidentId, level + 1, 0, 0);
			}
			else {
				markUnanswered(incident);
			}
			return List.of();
		}

		List<Long> created = this.notifications.prepareEscalation(incidentId, recipients, level, attempt);
		if (created.isEmpty()) {
			// Bu (kademe, deneme) daha önce işlenmiş: iş ikinci kez çalıştı (FR-4.3.5).
			return List.of();
		}
		this.incidents.setCurrentLevel(incidentId, level);
		if (level > 1 && attempt == 0) {
			this.incidents.addTimeline(incidentId, TimelineType.ESCALATED, this.messages.get("timeline.escalated", level));
		}
		long wait = (long) snapshot.level(level).waitMinutes() * this.secondsPerMinute;
		if (level < last) {
			this.scheduler.scheduleLevel(incidentId, level + 1, 0, wait);
		}
		else if (attempt < snapshot.finalLevelRepeatCount()) {
			this.scheduler.scheduleLevel(incidentId, last, attempt + 1, wait);
		}
		else {
			this.scheduler.scheduleFinalize(incidentId, wait);
		}
		log.debug("Kademe {} (deneme {}) bildirildi: olay {}", level, attempt, incidentId);
		return created;
	}

	void finalizeUnanswered(long incidentId) {
		this.tx.executeWithoutResult(status -> this.incidents.lockForEscalation(incidentId)
			.filter(Incident::isEscalating)
			.ifPresent(this::markUnanswered));
	}

	private void markUnanswered(Incident incident) {
		this.incidents.markUnanswered(incident.getId());
		this.notifications.notifyAdmins(incident, "mail.admin.unanswered.subject",
				this.messages.get("mail.admin.unanswered.body"));
	}

	/** Kademe 1: ekibin o anki nöbetçisi (takaslar dahil); Kademe 2-5: kopyadaki aktif hedefler. */
	private Set<Long> recipients(PolicySnapshot snapshot, int level, MonitoredService service) {
		if (level == 1) {
			return this.onCall.onCall(service.getTeam().getId(), this.clock.instant()).map(Set::of).orElse(Set.of());
		}
		return this.users.findByIds(snapshot.level(level).targetUserIds())
			.values()
			.stream()
			.filter(User::isActive)
			.map(User::getId)
			.collect(Collectors.toCollection(java.util.TreeSet::new));
	}

}
