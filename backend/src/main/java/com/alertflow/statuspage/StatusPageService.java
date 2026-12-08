package com.alertflow.statuspage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;

import com.alertflow.admin.MonitoredService;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.ServiceStatus;
import com.alertflow.common.error.Messages;
import com.alertflow.common.time.AppTime;
import com.alertflow.incident.IncidentService;
import com.alertflow.incident.IncidentStatus;

/**
 * Herkese açık durum sayfası (UC-7, PRD 7.9). Yalnızca aktif ve "durum sayfasında göster" işaretli servisler; olay
 * başlığı, iç not, kullanıcı adı ve ham alarm yok (FR-4.9.6). Yanıt 10 sn önbellekte (PERF-6).
 */
@Service
public class StatusPageService {

	static final Duration CACHE_TTL = Duration.ofSeconds(10);

	static final Duration RECENT = Duration.ofDays(30);

	private final ServiceAdminService services;

	private final IncidentService incidents;

	private final Messages messages;

	private final Clock clock;

	private final Cache<String, Status> cache = Caffeine.newBuilder().expireAfterWrite(CACHE_TTL).maximumSize(1).build();

	StatusPageService(ServiceAdminService services, IncidentService incidents, Messages messages, Clock clock) {
		this.services = services;
		this.incidents = incidents;
		this.messages = messages;
		this.clock = clock;
	}

	public record ServiceItem(String name, ServiceStatus status) {
	}

	public record Update(OffsetDateTime at, String stage, String message) {
	}

	public record Ongoing(String service, String stage, OffsetDateTime startedAt, List<Update> updates) {
	}

	public record Message(OffsetDateTime at, String message) {
	}

	public record Recent(String service, OffsetDateTime startedAt, OffsetDateTime resolvedAt, List<Message> messages) {
	}

	public record Status(ServiceStatus overallStatus, String overallText, List<ServiceItem> services,
			List<Ongoing> ongoing, List<Recent> recent, OffsetDateTime generatedAt) {
	}

	public Status status() {
		return this.cache.get("status", key -> build());
	}

	/** Testler önbelleği atlayabilsin. */
	void evict() {
		this.cache.invalidateAll();
	}

	private Status build() {
		Instant now = this.clock.instant();
		List<MonitoredService> visible = this.services.list()
			.stream()
			.filter(s -> s.isActive() && s.isShowOnStatusPage())
			.sorted(Comparator.comparing(MonitoredService::getName))
			.toList();
		Map<Long, String> names = visible.stream()
			.collect(Collectors.toMap(MonitoredService::getId, MonitoredService::getName));
		List<ServiceItem> items = visible.stream().map(s -> new ServiceItem(s.getName(), s.getStatus())).toList();

		ServiceStatus overall = items.stream()
			.map(ServiceItem::status)
			.max(Comparator.comparingInt(Enum::ordinal))
			.orElse(ServiceStatus.OPERATIONAL);
		long affected = items.stream().filter(s -> s.status() != ServiceStatus.OPERATIONAL).count();
		String overallText = affected == 0 ? this.messages.get("statusPage.allOperational")
				: this.messages.get("statusPage.affected", affected);

		List<Ongoing> ongoing = this.incidents.publicOngoing(names.keySet())
			.stream()
			.map(i -> new Ongoing(names.get(i.serviceId()), stageLabel(i.status()), AppTime.toApi(i.openedAt()),
					i.updates()
						.stream()
						.map(u -> new Update(AppTime.toApi(u.at()), stageLabel(u.stage()), u.message()))
						.toList()))
			.toList();
		List<Recent> recent = this.incidents.publicResolvedSince(names.keySet(), now.minus(RECENT))
			.stream()
			.map(i -> new Recent(names.get(i.serviceId()), AppTime.toApi(i.openedAt()), AppTime.toApi(i.resolvedAt()),
					i.updates().stream().map(u -> new Message(AppTime.toApi(u.at()), u.message())).toList()))
			.toList();
		return new Status(overall, overallText, items, ongoing, recent, AppTime.toApi(now));
	}

	/** PRD 6.2: Tetiklendi ve Üstlenildi kamuya "Sorun tespit edildi" olarak görünür. */
	private String stageLabel(IncidentStatus stage) {
		if (stage == null || stage == IncidentStatus.TRIGGERED || stage == IncidentStatus.ACKNOWLEDGED) {
			return this.messages.get("statusPage.detected");
		}
		return this.messages.get("status." + stage.name());
	}

}
