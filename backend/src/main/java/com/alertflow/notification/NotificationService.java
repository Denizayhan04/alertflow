package com.alertflow.notification;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.quartz.DateBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.TriggerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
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
import com.alertflow.incident.IncidentEvents;
import com.alertflow.incident.IncidentService;
import com.alertflow.incident.TimelineType;

/**
 * Bildirim gönderimi (PRD 6.6, FR-4.3.2, FR-4.3.8, FR-4.3.9): önce PENDING satırlar, sonra transaction dışında
 * gönderim, sonra SENT/FAILED ve zaman çizelgesi. Telegram'ı bağlı alıcıya Telegram ve e-posta, diğerlerine yalnızca
 * e-posta. Bir alıcıya giden iki kanal aynı üstlenme anahtarını taşır.
 */
@Service
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

	private static final String EMAIL = "EMAIL";

	private static final String TELEGRAM = "TELEGRAM";

	private final NotificationRepository repository;

	private final MailService mail;

	private final TelegramSender telegram;

	private final IncidentService incidents;

	private final ServiceAdminService services;

	private final UserAccountService users;

	private final AckTokenService ackTokens;

	private final Scheduler scheduler;

	private final Messages messages;

	private final Clock clock;

	private final TransactionTemplate tx;

	/** Commit sonrası dinleyicide okuma için ayrı transaction. */
	private final TransactionTemplate newTx;

	private final int smtpRetrySeconds;

	private final List<Integer> telegramRetrySeconds;

	NotificationService(NotificationRepository repository, MailService mail, TelegramSender telegram,
			IncidentService incidents, ServiceAdminService services, UserAccountService users, AckTokenService ackTokens,
			Scheduler scheduler, Messages messages, Clock clock, PlatformTransactionManager transactionManager,
			AlertFlowProperties properties) {
		this.repository = repository;
		this.mail = mail;
		this.telegram = telegram;
		this.incidents = incidents;
		this.services = services;
		this.users = users;
		this.ackTokens = ackTokens;
		this.scheduler = scheduler;
		this.messages = messages;
		this.clock = clock;
		this.tx = new TransactionTemplate(transactionManager);
		this.newTx = new TransactionTemplate(transactionManager);
		this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.smtpRetrySeconds = properties.notification().smtpRetrySeconds();
		this.telegramRetrySeconds = properties.notification().telegramRetrySeconds();
	}

	public record EscalationDelivery(long userId, Instant sentAt) {
	}

	/** Nöbet yükü için yükseltme bildirimleri (FR-4.8.5, PRD 6.4 son madde). */
	@Transactional(readOnly = true)
	public List<EscalationDelivery> escalationDeliveries(Instant from, Instant to) {
		return this.repository.escalationDeliveries(from, to)
			.stream()
			.map(r -> new EscalationDelivery(((Number) r[0]).longValue(), toInstant(r[1])))
			.toList();
	}

	private static Instant toInstant(Object value) {
		return switch (value) {
			case Instant i -> i;
			case java.time.OffsetDateTime o -> o.toInstant();
			case java.sql.Timestamp t -> t.toInstant();
			default -> throw new IllegalStateException("Beklenmeyen zaman türü: " + value.getClass());
		};
	}

	/**
	 * Yükseltme bildirimi satırlarını PENDING yazar (çağıranın transaction'ında). Daha önce yazılmış (olay, kişi, kanal,
	 * kademe, deneme) için satır oluşmaz; dönen liste yalnızca yeni satırlardır (FR-4.3.5).
	 */
	@Transactional
	public List<Long> prepareEscalation(long incidentId, Collection<Long> userIds, int level, int attempt) {
		List<Long> ids = new ArrayList<>();
		Map<Long, User> recipients = this.users.findByIds(userIds);
		for (Long userId : userIds) {
			User user = recipients.get(userId);
			if (user != null && user.getTelegramChatId() != null && this.telegram.isConfigured()) {
				this.repository.insertEscalation(incidentId, userId, TELEGRAM, level, attempt, this.clock.instant())
					.ifPresent(ids::add);
			}
			this.repository.insertEscalation(incidentId, userId, EMAIL, level, attempt, this.clock.instant())
				.ifPresent(ids::add);
		}
		return ids;
	}

	/** Transaction dışında çağrılır: dış gönderim sırasında veritabanı transaction'ı açık tutulmaz. */
	public void deliver(List<Long> notificationIds) {
		List<Delivery> deliveries = this.tx.execute(status -> deliveries(notificationIds));
		if (deliveries != null) {
			deliveries.forEach(this::deliver);
		}
	}

	void retryEmail(long notificationId) {
		retry(notificationId, 0);
	}

	void retryTelegram(long notificationId, int retryIndex) {
		retry(notificationId, retryIndex);
	}

	/** Aktif tüm Sistem Yöneticilerine bilgi e-postası (PRD 7.3); transaction varsa commit sonrasında gider. */
	public void notifyAdmins(Incident incident, String subjectKey, String body) {
		String subject = this.messages.get(subjectKey, incident.displayNumber());
		for (User admin : this.users.findActiveByRole(Role.SYSTEM_ADMIN)) {
			this.mail.send(admin.getEmail(), subject, "admin-notice", Map.of("firstName", admin.getFirstName(), "number",
					incident.displayNumber(), "body", body, "link", incidentLink(incident)));
		}
	}

	// ---- Yükseltme bildirimi ----

	/** Bir alıcıya bir kademe ve denemede gidecek kanallar ve içerik. Satır kimliği null ise o kanal yok. */
	private record Delivery(long incidentId, String recipientName, Long emailId, String emailTo, String subject,
			Map<String, Object> emailVars, Long telegramId, Long chatId, String telegramText, String ackToken) {
	}

	private List<Delivery> deliveries(List<Long> notificationIds) {
		Map<String, List<Notification>> groups = new LinkedHashMap<>();
		for (Notification n : this.repository.findAllById(notificationIds)) {
			if ("PENDING".equals(n.getStatus())) {
				groups.computeIfAbsent(n.getIncidentId() + "/" + n.getUserId() + "/" + n.getLevel() + "/" + n.getAttempt(),
						k -> new ArrayList<>())
					.add(n);
			}
		}
		List<Delivery> result = new ArrayList<>();
		groups.values().forEach(rows -> {
			Delivery d = delivery(rows);
			if (d != null) {
				result.add(d);
			}
		});
		return result;
	}

	/** İçerik ve kişiye özel üstlenme anahtarı (PRD 6.6, 6.7); transaction içinde. */
	private Delivery delivery(List<Notification> rows) {
		Notification first = rows.get(0);
		Incident incident = this.incidents.find(first.getIncidentId()).orElse(null);
		User user = this.users.findById(first.getUserId()).orElse(null);
		if (incident == null || user == null) {
			return null;
		}
		MonitoredService service = this.services.get(incident.getServiceId());
		String token = this.ackTokens.issue(incident.getId(), user.getId());
		Long emailId = null;
		Long telegramId = null;
		for (Notification n : rows) {
			if (EMAIL.equals(n.getChannel())) {
				emailId = n.getId();
			}
			else {
				telegramId = n.getId();
			}
		}
		String subject = this.messages.get("mail.incident.subject", incident.getSeverity().upperLabel(), service.getName(),
				incident.getTitle());
		Map<String, Object> vars = Map.of("firstName", user.getFirstName(), "number", incident.displayNumber(), "service",
				service.getName(), "severity", incident.getSeverity().upperLabel(), "title", incident.getTitle(), "openedAt",
				AppTime.display(incident.getOpenedAt()), "level", first.getLevel(), "ackLink",
				this.mail.link("/ustlen?t=" + token), "panelLink", incidentLink(incident));
		// IF-14: yalnızca numara, servis, önem, özet, açılış ve bağlantı.
		String text = this.messages.get("telegram.incident", incident.getSeverity().upperLabel(), incident.displayNumber(),
				service.getName(), incident.getTitle(), AppTime.display(incident.getOpenedAt()), incidentLink(incident));
		return new Delivery(incident.getId(), shortName(user), emailId, user.getEmail(), subject, vars, telegramId,
				user.getTelegramChatId(), text, token);
	}

	private void deliver(Delivery d) {
		List<String> sent = new ArrayList<>();
		if (d.telegramId() != null) {
			if (d.chatId() != null && sendTelegram(d)) {
				sent.add(this.messages.get("channel.TELEGRAM"));
			}
			else if (d.chatId() == null) {
				finalFailure(d.telegramId(), d.incidentId(), d.recipientName(), TELEGRAM, "Telegram bağlantısı yok");
			}
		}
		if (d.emailId() != null && sendEmail(d)) {
			sent.add(this.messages.get("channel.EMAIL"));
		}
		if (!sent.isEmpty()) {
			this.tx.executeWithoutResult(status -> this.incidents.addTimeline(d.incidentId(), TimelineType.NOTIFICATION_SENT,
					this.messages.get("timeline.notificationSent", d.recipientName(), String.join(", ", sent))));
			log.atInfo()
				.addKeyValue("incidentId", d.incidentId())
				.addKeyValue("channels", sent)
				.addKeyValue("at", this.clock.instant())
				.log("notification.sent");
		}
	}

	/** Döner: gönderildi mi. Başarısızsa ilk yeniden deneme zamanlanır (FR-4.3.8). */
	private boolean sendTelegram(Delivery d) {
		try {
			long messageId = this.telegram.sendIncident(d.chatId(), d.telegramText(), d.ackToken());
			this.tx.executeWithoutResult(status -> this.repository.findById(d.telegramId())
				.ifPresent(n -> n.sentTelegram(this.clock.instant(), messageId)));
			return true;
		}
		catch (RuntimeException ex) {
			log.warn("Telegram bildirimi gönderilemedi: notificationId={}: {}", d.telegramId(), ex.getMessage());
			this.tx.executeWithoutResult(status -> this.repository.findById(d.telegramId())
				.ifPresent(n -> n.retryPending(ex.getMessage())));
			scheduleRetry(TelegramRetryJob.class, "telegram-retry-" + d.telegramId() + "-0", d.telegramId(), 0,
					this.telegramRetrySeconds.get(0));
			return false;
		}
	}

	/** Döner: gönderildi mi. Başarısızsa tek yeniden deneme zamanlanır (PRD 6.6). */
	private boolean sendEmail(Delivery d) {
		try {
			this.mail.deliver(d.emailTo(), d.subject(), "incident", d.emailVars());
			this.tx.executeWithoutResult(status -> this.repository.findById(d.emailId())
				.ifPresent(n -> n.sent(this.clock.instant())));
			return true;
		}
		catch (RuntimeException ex) {
			log.warn("E-posta bildirimi gönderilemedi: notificationId={}", d.emailId(), ex);
			this.tx.executeWithoutResult(status -> this.repository.findById(d.emailId())
				.ifPresent(n -> n.retryPending(ex.getMessage())));
			scheduleRetry(EmailRetryJob.class, "email-retry-" + d.emailId(), d.emailId(), 0, this.smtpRetrySeconds);
			return false;
		}
	}

	/**
	 * Yeniden deneme: aynı kanalı yeniden gönderir (yeni anahtarla). Telegram'da {@code retryIndex} 0-2 (10, 30, 60 sn);
	 * son deneme de başarısızsa satır FAILED ve zaman çizelgesi (FR-4.3.9, 4.3-A4).
	 */
	private void retry(long notificationId, int retryIndex) {
		Delivery d = this.tx.execute(status -> this.repository.findById(notificationId)
			.filter(n -> "PENDING".equals(n.getStatus()))
			.map(n -> delivery(List.of(n)))
			.orElse(null));
		if (d == null) {
			return;
		}
		boolean isTelegram = d.telegramId() != null;
		String channel = isTelegram ? TELEGRAM : EMAIL;
		try {
			if (isTelegram) {
				if (d.chatId() == null) {
					throw new IllegalStateException("Telegram bağlantısı yok");
				}
				long messageId = this.telegram.sendIncident(d.chatId(), d.telegramText(), d.ackToken());
				this.tx.executeWithoutResult(status -> this.repository.findById(notificationId)
					.ifPresent(n -> n.sentTelegram(this.clock.instant(), messageId)));
			}
			else {
				this.mail.deliver(d.emailTo(), d.subject(), "incident", d.emailVars());
				this.tx.executeWithoutResult(status -> this.repository.findById(notificationId)
					.ifPresent(n -> n.sent(this.clock.instant())));
			}
			this.tx.executeWithoutResult(status -> this.incidents.addTimeline(d.incidentId(),
					TimelineType.NOTIFICATION_SENT, this.messages.get("timeline.notificationSent", d.recipientName(),
							this.messages.get("channel." + channel))));
		}
		catch (RuntimeException ex) {
			log.warn("Bildirim yeniden denemesi başarısız: notificationId={}, kanal={}, deneme={}: {}", notificationId,
					channel, retryIndex + 1, ex.getMessage());
			if (isTelegram && retryIndex + 1 < this.telegramRetrySeconds.size()) {
				this.tx.executeWithoutResult(status -> this.repository.findById(notificationId)
					.ifPresent(n -> n.retryPending(ex.getMessage())));
				scheduleRetry(TelegramRetryJob.class, "telegram-retry-" + notificationId + "-" + (retryIndex + 1),
						notificationId, retryIndex + 1, this.telegramRetrySeconds.get(retryIndex + 1));
			}
			else {
				finalFailure(notificationId, d.incidentId(), d.recipientName(), channel, ex.getMessage());
			}
		}
	}

	/** Kanal son kez başarısız: FAILED ve zaman çizelgesi; kişinin hiçbir kanalı kalmadıysa ulaşılamadı (4.3-A4). */
	private void finalFailure(long notificationId, long incidentId, String name, String channel, String error) {
		this.tx.executeWithoutResult(status -> {
			Notification n = this.repository.findById(notificationId).orElseThrow();
			n.failed(error);
			this.incidents.addTimeline(incidentId, TimelineType.NOTIFICATION_FAILED,
					this.messages.get("timeline.notificationFailed", name, this.messages.get("channel." + channel)));
			boolean allFailed = this.repository.findSiblings(n.getIncidentId(), n.getUserId(), n.getLevel(), n.getAttempt())
				.stream()
				.allMatch(s -> "FAILED".equals(s.getStatus()));
			if (allFailed) {
				this.incidents.addTimeline(incidentId, TimelineType.RECIPIENT_UNREACHABLE,
						this.messages.get("timeline.recipientUnreachable", name));
			}
		});
	}

	private void scheduleRetry(Class<? extends org.quartz.Job> type, String name, long notificationId, int retryIndex,
			int delaySeconds) {
		JobDetail job = JobBuilder.newJob(type)
			.withIdentity(name, "notification")
			.usingJobData("notificationId", notificationId)
			.usingJobData("retryIndex", retryIndex)
			.build();
		try {
			this.scheduler.scheduleJob(job, TriggerBuilder.newTrigger()
				.forJob(job)
				.startAt(DateBuilder.futureDate(delaySeconds, DateBuilder.IntervalUnit.SECOND))
				.withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
				.build());
		}
		catch (SchedulerException ex) {
			log.error("Yeniden deneme işi zamanlanamadı: notificationId={}", notificationId, ex);
		}
	}

	// ---- Üstlenme sonrası (FR-4.4.7, PRD 7.4) ----

	private record AckFanout(Incident incident, User acker, List<Notification> rows, Map<Long, User> users) {
	}

	/**
	 * Üstlenen kişinin Telegram mesajı "sizin tarafınızdan üstlenildi" olur; diğer alıcıların düğmesi kalkar ve onlara
	 * Telegram'ı bağlıysa Telegram, değilse e-postayla bilgi gider. Hatalar üstlenmeyi etkilemez.
	 */
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	void onAcknowledged(IncidentEvents.Acknowledged event) {
		try {
			AckFanout f = this.newTx.execute(status -> {
				Incident incident = this.incidents.find(event.incidentId()).orElseThrow();
				List<Notification> rows = this.repository.findEscalations(event.incidentId());
				Set<Long> ids = new LinkedHashSet<>();
				rows.forEach(n -> ids.add(n.getUserId()));
				ids.add(event.userId());
				Map<Long, User> users = this.users.findByIds(ids);
				return new AckFanout(incident, users.get(event.userId()), rows, users);
			});
			if (f == null || f.acker() == null) {
				return;
			}
			String at = AppTime.clock(f.incident().getAcknowledgedAt());
			String view = this.messages.get("telegram.viewIncident", incidentLink(f.incident()));
			for (Notification n : f.rows()) {
				User u = f.users().get(n.getUserId());
				if (!TELEGRAM.equals(n.getChannel()) || n.getTelegramMessageId() == null || u == null
						|| u.getTelegramChatId() == null) {
					continue;
				}
				if (u.getId().equals(f.acker().getId())) {
					this.telegram.editText(u.getTelegramChatId(), n.getTelegramMessageId(),
							this.messages.get("incident.ackedSelf", f.incident().displayNumber(), at) + "\n" + view);
				}
				else {
					this.telegram.removeButton(u.getTelegramChatId(), n.getTelegramMessageId());
				}
			}
			String info = this.messages.get("incident.ackedInfo", f.incident().displayNumber(), f.acker().fullName(), at);
			f.rows().stream().map(Notification::getUserId).distinct().filter(id -> !id.equals(f.acker().getId())).forEach(id -> {
				User u = f.users().get(id);
				if (u == null || !u.isActive()) {
					return;
				}
				if (u.getTelegramChatId() != null && this.telegram.isConfigured()) {
					try {
						this.telegram.sendText(u.getTelegramChatId(), info + "\n" + view);
						return;
					}
					catch (RuntimeException ex) {
						log.warn("Üstlenme bilgisi Telegram'la gönderilemedi, e-postaya düşülüyor: {}", ex.getMessage());
					}
				}
				// Commit sonrası çalışıyoruz: mail.send yeni bir commit beklerdi, doğrudan gönder.
				try {
					this.mail.deliver(u.getEmail(), this.messages.get("mail.ackInfo.subject", f.incident().displayNumber()),
							"admin-notice", Map.of("firstName", u.getFirstName(), "number", f.incident().displayNumber(),
									"body", info, "link", incidentLink(f.incident())));
				}
				catch (RuntimeException ex) {
					log.warn("Üstlenme bilgisi e-postayla gönderilemedi: olay {}", event.incidentId(), ex);
				}
			});
		}
		catch (RuntimeException ex) {
			log.error("Üstlenme bildirimleri gönderilemedi: olay {}", event.incidentId(), ex);
		}
	}

	private String incidentLink(Incident incident) {
		return this.mail.link("/olaylar/" + incident.getNumber());
	}

	/** Zaman çizelgesindeki kısa ad: "E. Kaya". */
	static String shortName(User user) {
		String first = user.getFirstName();
		return (first == null || first.isEmpty() ? "" : first.substring(0, 1) + ". ") + user.getLastName();
	}

}
