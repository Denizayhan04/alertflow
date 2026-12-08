package com.alertflow.webhook;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.audit.ClientIp;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.incident.AlertSource;
import com.alertflow.incident.IncidentService;
import com.alertflow.incident.IncidentService.AlertInput;

/** Webhook alıcıları (IF-3, IF-4, PRD 7.2). */
@RestController
class WebhookController {

	private static final int PER_MINUTE = 60;

	/** IF-16: anahtar başına dakikada 60 istek. Anahtar özetiyle tutulur; anahtar yenilenince sayaç da yenilenir. */
	private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
		.expireAfterAccess(Duration.ofMinutes(10))
		.maximumSize(10_000)
		.build();

	private final ServiceAdminService services;

	private final IncidentService incidents;

	private final AuditService audit;

	private final JsonMapper json;

	WebhookController(ServiceAdminService services, IncidentService incidents, AuditService audit, JsonMapper json) {
		this.services = services;
		this.incidents = incidents;
		this.audit = audit;
		this.json = json;
	}

	@PostMapping("/api/v1/webhooks/alertmanager")
	ResponseEntity<Map<String, Integer>> alertmanager(@RequestBody(required = false) String body,
			HttpServletRequest request) {
		MonitoredService service = authenticate(request);
		return accept(service, AlertSource.ALERTMANAGER, AlertParser.alertmanager(body, this.json));
	}

	@PostMapping("/api/v1/webhooks/generic")
	ResponseEntity<Map<String, Integer>> generic(@RequestBody(required = false) String body, HttpServletRequest request) {
		MonitoredService service = authenticate(request);
		return accept(service, AlertSource.GENERIC, AlertParser.generic(body, this.json));
	}

	private ResponseEntity<Map<String, Integer>> accept(MonitoredService service, AlertSource source, List<AlertInput> alerts) {
		int count;
		try {
			count = this.incidents.ingest(service, source, alerts);
		}
		catch (DataIntegrityViolationException ex) {
			// PRD 16: eşzamanlı açılış yarışı; ilk transaction geri alındı, yenisinde olay artık bulunur.
			count = this.incidents.ingest(service, source, alerts);
		}
		return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("receivedAlerts", count));
	}

	/** FR-4.2.3, FR-4.2.12, FR-4.13.7 ve IF-16. */
	private MonitoredService authenticate(HttpServletRequest request) {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		String key = (header != null && header.startsWith("Bearer ")) ? header.substring(7).trim() : null;
		MonitoredService service = (key == null || key.isEmpty()) ? null : this.services.findActiveByKey(key).orElse(null);
		if (service == null) {
			this.audit.record(AuditAction.WEBHOOK_AUTH_FAILED, null, ClientIp.of(request), "WEBHOOK", request.getRequestURI(),
					null);
			throw new ApiException(ErrorCode.GECERSIZ_ANAHTAR, "webhook.invalidKey");
		}
		Bucket bucket = this.buckets.get(service.getKeyHash(), k -> Bucket.builder()
			.addLimit(Bandwidth.builder().capacity(PER_MINUTE).refillIntervally(PER_MINUTE, Duration.ofMinutes(1)).build())
			.build());
		if (!bucket.tryConsume(1)) {
			throw new ApiException(ErrorCode.ISTEK_SINIRI, "error.rateLimit");
		}
		return service;
	}

}
