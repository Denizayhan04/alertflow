package com.alertflow.notification;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.TriggerBuilder;
import org.quartz.DateBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.Messages;
import com.alertflow.common.time.AppTime;
import com.alertflow.incident.AckTokenService;
import com.alertflow.incident.Incident;
import com.alertflow.incident.IncidentService;
import com.alertflow.incident.TimelineType;

/**
 * Bildirim gönderimi (PRD 6.6, FR-4.3.2, FR-4.3.9): önce PENDING satır, sonra transaction dışında gönderim, sonra
 * SENT/FAILED ve zaman çizelgesi. Telegram 1c'de; şimdilik yalnızca e-posta.
 */
@Service
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

	private final NotificationRepository repository;

	private final MailService mail;

	private final IncidentService incidents;

	private final ServiceAdminService services;

	private final UserAccountService users;

	private final AckTokenService ackTokens;

	private final Scheduler scheduler;

	private final Messages messages;

	private final Clock clock;

	private final TransactionTemplate tx;

	private final int smtpRetrySeconds;

	NotificationService(NotificationRepository repository, MailService mail,
			IncidentService incidents, ServiceAdminService services, UserAccountService users, AckTokenService ackTokens,
			Scheduler scheduler, Messages messages, Clock clock, PlatformTransactionManager transactionManager,
			AlertFlowProperties properties) {
		this.repository = repository;
		this.mail = mail;
		this.incidents = incidents;
		this.services = services;
		this.users = users;
		this.ackTokens = ackTokens;
		this.scheduler = scheduler;
		this.messages = messages;
		this.clock = clock;
		this.tx = new TransactionTemplate(transactionManager);
		this.smtpRetrySeconds = properties.notification().smtpRetrySeconds();
	}

	/**
	 * Yükseltme bildirimi satırlarını PENDING yazar (çağıranın transaction'ında). Daha önce yazılmış (olay, kişi,
	 * kademe, deneme) için satır oluşmaz; dönen liste yalnızca yeni satırlardır (FR-4.3.5).
	 */
	@Transactional
	public List<Long> prepareEscalation(long incidentId, Collection<Long> userIds, int level, int attempt) {
		List<Long> ids = new ArrayList<>();
		for (Long userId : userIds) {
			// Telegram yapılandırılmamışsa yalnızca e-posta (PRD 6.6); Telegram kanalı 1c'de eklenecek.
			this.repository.insertEscalation(incidentId, userId, "EMAIL", level, attempt, this.clock.instant())
				.ifPresent(ids::add);
		}
		return ids;
	}

	/** Transaction dışında çağrılır: dış gönderim sırasında veritabanı transaction'ı açık tutulmaz. */
	public void deliver(List<Long> notificationIds) {
		notificationIds.forEach(id -> sendEmail(id, false));
	}

	void retryEmail(long notificationId) {
		sendEmail(notificationId, true);
	}

	/** Aktif tüm Sistem Yöneticilerine bilgi e-postası (PRD 7.3); transaction varsa commit sonrasında gider. */
	public void notifyAdmins(Incident incident, String subjectKey, String body) {
		String subject = this.messages.get(subjectKey, incident.displayNumber());
		for (User admin : this.users.findActiveByRole(Role.SYSTEM_ADMIN)) {
			this.mail.send(admin.getEmail(), subject, "admin-notice", Map.of("firstName", admin.getFirstName(), "number",
					incident.displayNumber(), "body", body, "link", this.mail.link("/olaylar/" + incident.getNumber())));
		}
	}

	private record EmailContent(String to, String subject, Map<String, Object> vars, long incidentId, String name) {
	}

	private void sendEmail(long notificationId, boolean isRetry) {
		EmailContent content = this.tx.execute(status -> content(notificationId));
		if (content == null) {
			return;
		}
		try {
			this.mail.deliver(content.to(), content.subject(), "incident", content.vars());
			this.tx.executeWithoutResult(status -> {
				this.repository.findById(notificationId).ifPresent(n -> n.sent(this.clock.instant()));
				this.incidents.addTimeline(content.incidentId(), TimelineType.NOTIFICATION_SENT,
						this.messages.get("timeline.notificationSent", content.name(), this.messages.get("channel.EMAIL")));
			});
			log.atInfo()
				.addKeyValue("incidentId", content.incidentId())
				.addKeyValue("channel", "EMAIL")
				.addKeyValue("at", this.clock.instant())
				.log("notification.sent");
		}
		catch (RuntimeException ex) {
			log.warn("E-posta bildirimi gönderilemedi: notificationId={}, yenidenDeneme={}", notificationId, isRetry, ex);
			if (!isRetry) {
				this.tx.executeWithoutResult(status -> this.repository.findById(notificationId)
					.ifPresent(n -> n.retryPending(ex.getMessage())));
				scheduleRetry(notificationId);
			}
			else {
				this.tx.executeWithoutResult(status -> {
					this.repository.findById(notificationId).ifPresent(n -> n.failed(ex.getMessage()));
					this.incidents.addTimeline(content.incidentId(), TimelineType.NOTIFICATION_FAILED,
							this.messages.get("timeline.notificationFailed", content.name(), this.messages.get("channel.EMAIL")));
					// Telegram olmadığı için e-posta tek kanaldır: kişiye hiçbir kanaldan ulaşılamadı (4.3-A4).
					this.incidents.addTimeline(content.incidentId(), TimelineType.RECIPIENT_UNREACHABLE,
							this.messages.get("timeline.recipientUnreachable", content.name()));
				});
			}
		}
	}

	private EmailContent content(long notificationId) {
		Notification n = this.repository.findById(notificationId).orElse(null);
		if (n == null || !"PENDING".equals(n.getStatus())) {
			return null;
		}
		Incident incident = this.incidents.find(n.getIncidentId()).orElse(null);
		User user = this.users.findById(n.getUserId()).orElse(null);
		if (incident == null || user == null) {
			return null;
		}
		MonitoredService service = this.services.get(incident.getServiceId());
		String token = this.ackTokens.issue(incident.getId(), user.getId());
		String subject = this.messages.get("mail.incident.subject", incident.getSeverity().upperLabel(), service.getName(),
				incident.getTitle());
		Map<String, Object> vars = Map.of("firstName", user.getFirstName(), "number", incident.displayNumber(), "service",
				service.getName(), "severity", incident.getSeverity().upperLabel(), "title", incident.getTitle(), "openedAt",
				AppTime.display(incident.getOpenedAt()), "level", n.getLevel(), "ackLink", this.mail.link("/ustlen?t=" + token),
				"panelLink", this.mail.link("/olaylar/" + incident.getNumber()));
		return new EmailContent(user.getEmail(), subject, vars, incident.getId(), shortName(user));
	}

	/** Zaman çizelgesindeki kısa ad: "E. Kaya". */
	static String shortName(User user) {
		String first = user.getFirstName();
		return (first == null || first.isEmpty() ? "" : first.substring(0, 1) + ". ") + user.getLastName();
	}

	private void scheduleRetry(long notificationId) {
		JobDetail job = JobBuilder.newJob(EmailRetryJob.class)
			.withIdentity("email-retry-" + notificationId, "notification")
			.usingJobData("notificationId", notificationId)
			.build();
		try {
			this.scheduler.scheduleJob(job, TriggerBuilder.newTrigger()
				.forJob(job)
				.startAt(DateBuilder.futureDate(this.smtpRetrySeconds, DateBuilder.IntervalUnit.SECOND))
				.withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
				.build());
		}
		catch (SchedulerException ex) {
			log.error("E-posta yeniden deneme işi zamanlanamadı: notificationId={}", notificationId, ex);
		}
	}

}
