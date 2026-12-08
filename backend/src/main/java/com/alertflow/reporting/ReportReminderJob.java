package com.alertflow.reporting;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserStatus;
import com.alertflow.common.error.Messages;
import com.alertflow.incident.Incident;
import com.alertflow.incident.IncidentService;
import com.alertflow.notification.MailService;

/** FR-4.7.7: kapanıştan 72 saat sonra hâlâ yayımlanmamış rapor için üstlenen kişiye bir kez hatırlatma (saatlik). */
@DisallowConcurrentExecution
public class ReportReminderJob implements Job {

	private final Reminders reminders;

	public ReportReminderJob(Reminders reminders) {
		this.reminders = reminders;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.reminders.run();
	}

	@Service
	public static class Reminders {

		static final Duration AFTER = Duration.ofHours(72);

		private final IncidentService incidents;

		private final IncidentReportRepository reports;

		private final UserAccountService users;

		private final MailService mail;

		private final Messages messages;

		private final Clock clock;

		Reminders(IncidentService incidents, IncidentReportRepository reports, UserAccountService users, MailService mail,
				Messages messages, Clock clock) {
			this.incidents = incidents;
			this.reports = reports;
			this.users = users;
			this.mail = mail;
			this.messages = messages;
			this.clock = clock;
		}

		@Transactional
		public void run() {
			Instant before = this.clock.instant().minus(AFTER);
			for (Incident incident : this.incidents.reportReminderCandidates(before)) {
				boolean published = this.reports.findByIncidentId(incident.getId())
					.map(IncidentReport::isPublished)
					.orElse(false);
				// Bayrak her durumda kalkar: yayımlanmış rapor için de bir daha bakılmaz.
				this.incidents.markReportReminderSent(incident.getId());
				if (published) {
					continue;
				}
				this.users.findById(incident.getAcknowledgedBy())
					.filter(u -> u.getStatus() == UserStatus.ACTIVE)
					.ifPresent(user -> this.mail.send(user.getEmail(),
							this.messages.get("mail.reportReminder.subject", "OLY-" + incident.getNumber()), "report-reminder",
							Map.of("firstName", user.getFirstName(), "number", "OLY-" + incident.getNumber(), "title",
									incident.getTitle(), "link", this.mail.link("/olaylar/" + incident.getNumber() + "/rapor"))));
			}
		}

	}

	@Configuration(proxyBeanMethods = false)
	static class Schedule {

		@Bean
		JobDetail reportReminderJob() {
			return JobBuilder.newJob(ReportReminderJob.class).withIdentity("report-reminder").storeDurably().build();
		}

		@Bean
		Trigger reportReminderTrigger(JobDetail reportReminderJob) {
			return TriggerBuilder.newTrigger()
				.forJob(reportReminderJob)
				.withIdentity("report-reminder")
				.withSchedule(SimpleScheduleBuilder.repeatHourlyForever())
				.build();
		}

	}

}
