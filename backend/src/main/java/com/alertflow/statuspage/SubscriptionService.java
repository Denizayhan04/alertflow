package com.alertflow.statuspage;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.common.error.Messages;
import com.alertflow.common.time.AppTime;
import com.alertflow.incident.IncidentEvents;
import com.alertflow.notification.MailService;

/** Durum bildirimlerine abonelik (UC-8, PRD 7.10) ve abonelere kamuya açık mesaj e-postası (FR-4.5.8, FR-4.6.6). */
@Service
public class SubscriptionService {

	private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

	private static final Duration CONFIRM_VALIDITY = Duration.ofHours(24);

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	private static final SecureRandom RANDOM = new SecureRandom();

	private final SubscriberRepository subscribers;

	private final ServiceAdminService services;

	private final MailService mail;

	private final SubscriptionRateLimiter rateLimiter;

	private final Messages messages;

	private final JsonMapper json;

	private final Clock clock;

	private final String secret;

	SubscriptionService(SubscriberRepository subscribers, ServiceAdminService services, MailService mail,
			SubscriptionRateLimiter rateLimiter, Messages messages, JsonMapper json, Clock clock,
			AlertFlowProperties properties) {
		this.subscribers = subscribers;
		this.services = services;
		this.mail = mail;
		this.rateLimiter = rateLimiter;
		this.messages = messages;
		this.json = json;
		this.clock = clock;
		this.secret = properties.signingSecret();
	}

	public record ServiceOption(long id, String name) {
	}

	record Selection(boolean allServices, List<Long> serviceIds) {
	}

	/** Formda seçilebilen servisler: etkin ve durum sayfasında görünenler. */
	@Transactional(readOnly = true)
	public List<ServiceOption> serviceOptions() {
		return this.services.list()
			.stream()
			.filter(s -> s.isActive() && s.isShowOnStatusPage())
			.map(s -> new ServiceOption(s.getId(), s.getName()))
			.toList();
	}

	/** FR-4.10.1-4: her durumda aynı yanıt; onay bağlantısı e-postayla gider. */
	@Transactional
	public void subscribe(String rawEmail, boolean allServices, List<Long> serviceIds, boolean kvkkAccepted,
			String ip) {
		if (!this.rateLimiter.tryAcquire(ip)) {
			throw new ApiException(ErrorCode.ISTEK_SINIRI, "error.rateLimit");
		}
		String email = rawEmail == null ? "" : rawEmail.strip().toLowerCase(Locale.ROOT);
		Set<Long> selected = new LinkedHashSet<>(serviceIds == null ? List.of() : serviceIds);
		Map<String, String> fields = new LinkedHashMap<>();
		if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
			fields.put("email", "validation.email");
		}
		Set<Long> allowed = new LinkedHashSet<>(serviceOptions().stream().map(ServiceOption::id).toList());
		if (!allServices && (selected.isEmpty() || !allowed.containsAll(selected))) {
			fields.put("serviceIds", "subscription.servicesRequired");
		}
		if (!kvkkAccepted) {
			fields.put("kvkkAccepted", "subscription.kvkkRequired");
		}
		if (!fields.isEmpty()) {
			throw new ApiException(ErrorCode.DOGRULAMA_HATASI, "error.validation", fields, null);
		}
		Instant now = this.clock.instant();
		Subscriber subscriber = this.subscribers.findByEmail(email).orElse(null);
		if (subscriber == null) {
			subscriber = new Subscriber(email, sha256(unsubscribeToken(email, now)), now);
			subscriber.select(allServices, selected);
		}
		else if (subscriber.isConfirmed()) {
			// 4.10-A2: mevcut seçim yeni onaya kadar geçerli kalır.
			subscriber.setPendingSelection(this.json.writeValueAsString(new Selection(allServices, List.copyOf(selected))));
		}
		else {
			subscriber.select(allServices, selected);
		}
		String token = randomToken();
		subscriber.newConfirmToken(sha256(token), now.plus(CONFIRM_VALIDITY), now);
		this.subscribers.save(subscriber);
		this.mail.send(email, this.messages.get("subscription.confirmSubject"), "subscription-confirm",
				Map.of("link", this.mail.link("/durum/abonelik-onay?t=" + token)));
	}

	/** FR-4.10.2: 24 saat geçerli, tek kullanımlık. 4.10-A3: süresi dolmuşsa 410. */
	@Transactional
	public void confirm(String token) {
		Instant now = this.clock.instant();
		Subscriber subscriber = this.subscribers.findByConfirmTokenHash(sha256(token == null ? "" : token))
			.filter(s -> s.isConfirmTokenUsableAt(now))
			.orElseThrow(() -> new ApiException(ErrorCode.SURESI_DOLDU, "subscription.expired"));
		if (subscriber.getPendingSelection() != null) {
			Selection pending = this.json.readValue(subscriber.getPendingSelection(), Selection.class);
			subscriber.select(pending.allServices(), new LinkedHashSet<>(pending.serviceIds()));
		}
		subscriber.confirm(now);
	}

	public record UnsubscribeInfo(String email) {
	}

	@Transactional(readOnly = true)
	public UnsubscribeInfo unsubscribeInfo(String token) {
		return this.subscribers.findByUnsubscribeTokenHash(sha256(token))
			.map(s -> new UnsubscribeInfo(s.getEmail()))
			.orElseThrow(() -> new ApiException(ErrorCode.SURESI_DOLDU, "subscription.unsubscribeInvalid"));
	}

	/** FR-4.10.6: kayıt (e-posta adresi dahil) silinir. Bilinmeyen bağlantıda da aynı yanıt. */
	@Transactional
	public void unsubscribe(String token) {
		this.subscribers.findByUnsubscribeTokenHash(sha256(token)).ifPresent(this.subscribers::delete);
	}

	/** FR-4.10.3: saatlik temizlik. */
	@Transactional
	public int deleteExpiredUnconfirmed() {
		return this.subscribers.deleteExpiredUnconfirmed(this.clock.instant());
	}

	/** FR-4.5.8, FR-4.6.6, FR-4.10.7: commit sonrasında onaylı abonelere gider. İç not ve kişi adı yok (BR-10). */
	@TransactionalEventListener
	void onPublicMessage(IncidentEvents.PublicMessagePublished event) {
		MonitoredService service = this.services.get(event.serviceId());
		String stage = this.messages.get("status." + event.stage().name());
		String subject = this.messages.get("subscription.updateSubject", service.getName(), stage);
		for (Subscriber s : this.subscribers.findRecipients(event.serviceId())) {
			String token = unsubscribeToken(s.getEmail(), s.getCreatedAt());
			try {
				this.mail.deliver(s.getEmail(), subject, "status-update",
						Map.of("serviceName", service.getName(), "stage", stage, "message", event.message(), "at",
								AppTime.display(event.at()), "statusLink", this.mail.link("/durum"), "unsubscribeLink",
								this.mail.link("/durum/abonelik-iptal?t=" + token)),
						Map.of("List-Unsubscribe", "<" + this.mail.link("/api/v1/public/subscriptions/unsubscribe/" + token) + ">",
								"List-Unsubscribe-Post", "List-Unsubscribe=One-Click"));
			}
			catch (RuntimeException ex) {
				log.error("Abone e-postası gönderilemedi: aboneId={}", s.getId(), ex);
			}
		}
	}

	/**
	 * Çıkış bağlantısı her e-postada yeniden üretilebilsin diye rastgele değil, imza anahtarıyla türetilir; veritabanında
	 * yalnızca özeti durur.
	 */
	private String unsubscribeToken(String email, Instant createdAt) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(this.secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] sig = mac.doFinal(("unsubscribe:" + email + ":" + createdAt.toEpochMilli()).getBytes(StandardCharsets.UTF_8));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String randomToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static String sha256(String value) {
		return ServiceAdminService.sha256Hex(value);
	}

}
