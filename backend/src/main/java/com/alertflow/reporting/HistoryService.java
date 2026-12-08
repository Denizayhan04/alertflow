package com.alertflow.reporting;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.time.AppTime;
import com.alertflow.incident.IncidentHistoryQueries;
import com.alertflow.incident.IncidentHistoryQueries.Filter;
import com.alertflow.incident.IncidentStatus;
import com.alertflow.incident.Severity;
import com.alertflow.notification.NotificationService;
import com.alertflow.notification.NotificationService.EscalationDelivery;
import com.alertflow.oncall.OnCallService;

/** Olay geçmişi ve nöbet yükü (UC-6, FR-4.8.1-6). Erişim SA ve SUP (FR-4.8.7, SecurityConfig). */
@Service
class HistoryService {

	static final int PAGE_SIZE = 25;

	private final IncidentHistoryQueries incidents;

	private final IncidentReportRepository reports;

	private final OnCallService onCall;

	private final NotificationService notifications;

	private final UserAccountService users;

	private final Clock clock;

	HistoryService(IncidentHistoryQueries incidents, IncidentReportRepository reports, OnCallService onCall,
			NotificationService notifications, UserAccountService users, Clock clock) {
		this.incidents = incidents;
		this.reports = reports;
		this.onCall = onCall;
		this.notifications = notifications;
		this.users = users;
		this.clock = clock;
	}

	record Range(Instant from, Instant to) {
	}

	record IncidentRow(long number, String displayNumber, String serviceName, Severity severity, IncidentStatus status,
			java.time.OffsetDateTime openedAt, Long mttaMinutes, Long mttrMinutes, IncidentReport.Status reportStatus) {
	}

	record IncidentPage(List<IncidentRow> items, int page, int size, long total) {
	}

	record TeamAverage(String teamName, Long avgMttaMinutes, Long avgMttrMinutes) {
	}

	record Summary(long total, long escalated, double escalatedRate, List<TeamAverage> teams) {
	}

	/** MTTA ve MTTR kişi bazında yok (BR-11, FR-4.8.6). */
	record Load(long userId, String name, double onCallHours, long notifications, long nightNotifications) {
	}

	/** Varsayılan son 30 gün; tarih günleri İstanbul saatine göre, bitiş günü dahil. 4.8-A2: en fazla 1 yıl. */
	Range range(LocalDate from, LocalDate to) {
		LocalDate today = LocalDate.now(this.clock.withZone(AppTime.ZONE));
		LocalDate end = to == null ? today : to;
		LocalDate start = from == null ? end.minusDays(30) : from;
		if (end.isBefore(start)) {
			throw ApiException.field("to", "history.rangeOrder");
		}
		if (start.plusYears(1).isBefore(end)) {
			throw ApiException.field("to", "history.rangeTooLong");
		}
		return new Range(start.atStartOfDay(AppTime.ZONE).toInstant(),
				end.plusDays(1).atStartOfDay(AppTime.ZONE).toInstant());
	}

	@Transactional(readOnly = true)
	IncidentPage list(Range range, Long serviceId, Long teamId, Severity severity, IncidentStatus status, int page) {
		int p = Math.max(page, 0);
		IncidentHistoryQueries.Page result = this.incidents
			.list(new Filter(range.from(), range.to(), serviceId, teamId, severity, status), p, PAGE_SIZE);
		Map<Long, IncidentReport.Status> reportStatus = this.reports
			.findByIncidentIdIn(result.rows().stream().map(IncidentHistoryQueries.Row::incidentId).toList())
			.stream()
			.collect(Collectors.toMap(IncidentReport::getIncidentId, IncidentReport::getStatus));
		List<IncidentRow> items = result.rows()
			.stream()
			.map(r -> new IncidentRow(r.number(), r.displayNumber(), r.serviceName(), r.severity(), r.status(),
					r.openedAt(), minutes(r.acknowledgeSeconds()), minutes(r.resolveSeconds()),
					reportStatus.get(r.incidentId())))
			.toList();
		return new IncidentPage(items, p, PAGE_SIZE, result.total());
	}

	@Transactional(readOnly = true)
	Summary summary(Range range, Long serviceId, Long teamId, Severity severity, IncidentStatus status) {
		IncidentHistoryQueries.Summary s = this.incidents
			.summary(new Filter(range.from(), range.to(), serviceId, teamId, severity, status));
		double rate = s.total() == 0 ? 0 : Math.round(1000.0 * s.escalated() / s.total()) / 10.0;
		List<TeamAverage> teams = s.teams()
			.stream()
			.map(t -> new TeamAverage(t.teamName(), minutes(t.avgAcknowledgeSeconds()), minutes(t.avgResolveSeconds())))
			.toList();
		return new Summary(s.total(), s.escalated(), rate, teams);
	}

	/** FR-4.8.5, PRD 6.4: nöbet saati, yükseltme bildirimi sayısı ve 00:00-07:00 arası bildirim sayısı. */
	@Transactional(readOnly = true)
	List<Load> onCallLoad(Range range) {
		Instant end = range.to().isAfter(this.clock.instant()) ? this.clock.instant() : range.to();
		Map<Long, Duration> durations = end.isAfter(range.from()) ? this.onCall.onCallDurations(range.from(), end)
				: Map.of();
		Map<Long, long[]> counts = new HashMap<>();
		for (EscalationDelivery d : this.notifications.escalationDeliveries(range.from(), range.to())) {
			long[] c = counts.computeIfAbsent(d.userId(), k -> new long[2]);
			c[0]++;
			if (d.sentAt().atZone(AppTime.ZONE).getHour() < 7) {
				c[1]++;
			}
		}
		Set<Long> ids = new TreeSet<>(durations.keySet());
		ids.addAll(counts.keySet());
		Map<Long, User> people = this.users.findByIds(ids);
		List<Load> result = new ArrayList<>();
		for (long id : ids) {
			long[] c = counts.getOrDefault(id, new long[2]);
			double hours = Math.round(durations.getOrDefault(id, Duration.ZERO).toMinutes() / 6.0) / 10.0;
			User u = people.get(id);
			result.add(new Load(id, u == null ? "#" + id : u.fullName(), hours, c[0], c[1]));
		}
		result.sort(Comparator.comparing(Load::name, String.CASE_INSENSITIVE_ORDER));
		return result;
	}

	private static Long minutes(Number seconds) {
		return seconds == null ? null : Math.round(seconds.doubleValue() / 60.0);
	}

}
