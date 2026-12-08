package com.alertflow.reporting;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.common.time.AppTime;
import com.alertflow.incident.IncidentActionService;
import com.alertflow.incident.IncidentActionService.Detail;
import com.alertflow.incident.IncidentActionService.ReportContext;
import com.alertflow.incident.IncidentActionService.TimelineItem;
import com.alertflow.incident.IncidentStatus;
import com.alertflow.incident.Severity;

/** Olay raporu (UC-5, FR-4.7.1-6). */
@Service
public class ReportService {

	static final int ROOT_CAUSE_MIN = 20;

	static final int TEXT_MAX = 4000;

	static final int ACTION_MAX = 500;

	private final IncidentReportRepository reports;

	private final IncidentActionService incidents;

	private final UserAccountService users;

	private final AuditService audit;

	private final Clock clock;

	ReportService(IncidentReportRepository reports, IncidentActionService incidents, UserAccountService users,
			AuditService audit, Clock clock) {
		this.reports = reports;
		this.incidents = incidents;
		this.users = users;
		this.audit = audit;
		this.clock = clock;
	}

	public record ActionInput(String description, Long ownerUserId, LocalDate dueDate) {
	}

	public record ReportInput(String summary, String rootCause, String impact, List<ActionInput> actions) {
	}

	public record ActionView(String description, Long ownerUserId, String ownerName, LocalDate dueDate) {
	}

	public record Person(long id, String name) {
	}

	/** Otomatik alanlar (PRD 7.7 uygulama notları). MTTA ve MTTR dakika (FR-4.7.3). */
	public record IncidentInfo(long number, String displayNumber, String title, String serviceName, String teamName,
			Severity severity, int alertCount, OffsetDateTime openedAt, OffsetDateTime acknowledgedAt,
			String acknowledgedBy, OffsetDateTime resolvedAt, Long mttaMinutes, Long mttrMinutes,
			List<TimelineItem> timeline) {
	}

	public record ReportView(IncidentReport.Status status, String summary, String rootCause, String impact,
			List<ActionView> actions, OffsetDateTime publishedAt, String publishedBy, IncidentInfo incident,
			boolean canEdit, List<Person> assignableUsers) {
	}

	@Transactional
	public ReportView create(long number, long userId) {
		ReportContext ctx = this.incidents.reportContext(number, userId);
		if (ctx.detail().status() != IncidentStatus.RESOLVED) {
			throw ApiException.conflict("report.notResolved");
		}
		IncidentReport report = this.reports.findByIncidentId(ctx.incidentId()).orElse(null);
		if (report == null) {
			requireWrite(ctx);
			report = this.reports.save(new IncidentReport(ctx.incidentId(), userId, this.clock.instant()));
		}
		return view(report, ctx);
	}

	@Transactional(readOnly = true)
	public ReportView get(long number, long userId) {
		ReportContext ctx = this.incidents.reportContext(number, userId);
		return view(visible(ctx), ctx);
	}

	/** Taslak kaydı (4.7-A1): eksik alanlara izin verilir, yalnızca uzunluklar denetlenir. */
	@Transactional
	public ReportView save(long number, long userId, ReportInput input) {
		ReportContext ctx = this.incidents.reportContext(number, userId);
		IncidentReport report = editable(ctx);
		List<ReportAction> actions = toActions(input);
		report.update(clean(input.summary()), clean(input.rootCause()), clean(input.impact()), actions,
				this.clock.instant());
		return view(report, ctx);
	}

	/** Yayımlama (FR-4.7.4, FR-4.7.5): eksikler alan bazında döner, taslak korunur. */
	@Transactional(noRollbackFor = ApiException.class)
	public ReportView publish(long number, long userId, ReportInput input) {
		ReportContext ctx = this.incidents.reportContext(number, userId);
		IncidentReport report = editable(ctx);
		report.update(clean(input.summary()), clean(input.rootCause()), clean(input.impact()), toActions(input),
				this.clock.instant());
		validateForPublish(report);
		report.publish(userId, this.clock.instant());
		this.audit.record(AuditAction.REPORT_PUBLISHED, userId, null, "INCIDENT", ctx.detail().displayNumber(), null);
		return view(report, ctx);
	}

	@Transactional(readOnly = true)
	public ReportView published(long number, long userId) {
		ReportView view = get(number, userId);
		if (view.status() != IncidentReport.Status.PUBLISHED) {
			throw ApiException.conflict("report.notPublished");
		}
		return view;
	}

	private IncidentReport visible(ReportContext ctx) {
		IncidentReport report = this.reports.findByIncidentId(ctx.incidentId()).orElseThrow(ApiException::notFound);
		// Taslağı yalnızca yazabilen görür; diğer panel kullanıcıları yayımlanmış raporu görür (PRD 7.7).
		if (!report.isPublished() && !ctx.canWrite()) {
			throw ApiException.notFound();
		}
		return report;
	}

	private IncidentReport editable(ReportContext ctx) {
		IncidentReport report = visible(ctx);
		if (report.isPublished()) {
			throw ApiException.conflict("report.published");
		}
		requireWrite(ctx);
		return report;
	}

	private static void requireWrite(ReportContext ctx) {
		if (!ctx.canWrite()) {
			throw new ApiException(ErrorCode.YETKISIZ, "error.forbidden");
		}
	}

	private List<ReportAction> toActions(ReportInput input) {
		Map<String, String> fields = new LinkedHashMap<>();
		check(fields, "summary", input.summary(), TEXT_MAX);
		check(fields, "rootCause", input.rootCause(), TEXT_MAX);
		check(fields, "impact", input.impact(), TEXT_MAX);
		List<ActionInput> inputs = input.actions() == null ? List.of() : input.actions();
		List<ReportAction> actions = new ArrayList<>();
		for (int i = 0; i < inputs.size(); i++) {
			ActionInput a = inputs.get(i);
			String description = clean(a.description());
			if (description == null || description.length() > ACTION_MAX) {
				fields.put("actions[" + i + "].description", "report.actionDescription");
			}
			actions.add(new ReportAction(i + 1, description, a.ownerUserId(), a.dueDate()));
		}
		if (!fields.isEmpty()) {
			throw new ApiException(ErrorCode.DOGRULAMA_HATASI, "error.validation", fields, null);
		}
		return actions;
	}

	private static void check(Map<String, String> fields, String name, String value, int max) {
		if (value != null && value.strip().length() > max) {
			fields.put(name, "report.tooLong");
		}
	}

	private void validateForPublish(IncidentReport report) {
		Map<String, String> fields = new LinkedHashMap<>();
		if (report.getSummary() == null) {
			fields.put("summary", "report.summaryRequired");
		}
		if (report.getRootCause() == null || report.getRootCause().length() < ROOT_CAUSE_MIN) {
			fields.put("rootCause", "report.rootCause");
		}
		if (report.getImpact() == null) {
			fields.put("impact", "report.impactRequired");
		}
		if (report.getActions().isEmpty()) {
			fields.put("actions", "report.actionsRequired");
		}
		LocalDate today = LocalDate.now(this.clock.withZone(AppTime.ZONE));
		for (int i = 0; i < report.getActions().size(); i++) {
			ReportAction a = report.getActions().get(i);
			Optional<User> owner = a.getOwnerUserId() == null ? Optional.empty()
					: this.users.findById(a.getOwnerUserId()).filter(User::isActive);
			if (owner.isEmpty()) {
				fields.put("actions[" + i + "].ownerUserId", "report.owner");
			}
			if (a.getDueDate() == null || a.getDueDate().isBefore(today)) {
				fields.put("actions[" + i + "].dueDate", "report.dueDate");
			}
		}
		if (!fields.isEmpty()) {
			throw new ApiException(ErrorCode.DOGRULAMA_HATASI, "report.incomplete", fields, null);
		}
	}

	private ReportView view(IncidentReport report, ReportContext ctx) {
		Detail d = ctx.detail();
		IncidentInfo info = new IncidentInfo(d.number(), d.displayNumber(), d.title(), d.serviceName(), d.teamName(),
				d.severity(), d.alertCount(), d.openedAt(), d.acknowledgedAt(), d.acknowledgedBy(), d.resolvedAt(),
				minutes(d.acknowledgeSeconds()), minutes(d.resolveSeconds()), d.timeline());
		List<ActionView> actions = report.getActions()
			.stream()
			.map(a -> new ActionView(a.getDescription(), a.getOwnerUserId(), name(a.getOwnerUserId()), a.getDueDate()))
			.toList();
		boolean canEdit = !report.isPublished() && ctx.canWrite();
		List<Person> assignable = canEdit
				? this.users.findActive().stream().map(u -> new Person(u.getId(), u.fullName())).toList() : List.of();
		return new ReportView(report.getStatus(), report.getSummary(), report.getRootCause(), report.getImpact(),
				actions, AppTime.toApi(report.getPublishedAt()), name(report.getPublishedBy()), info, canEdit,
				assignable);
	}

	private String name(Long userId) {
		return userId == null ? null : this.users.findById(userId).map(User::fullName).orElse(null);
	}

	private static Long minutes(Long seconds) {
		return seconds == null ? null : Math.round(seconds / 60.0);
	}

	private static String clean(String text) {
		return (text == null || text.isBlank()) ? null : text.strip();
	}

}
