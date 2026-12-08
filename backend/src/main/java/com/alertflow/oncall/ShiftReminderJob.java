package com.alertflow.oncall;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import org.quartz.CronScheduleBuilder;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Service;

import com.alertflow.admin.Team;
import com.alertflow.admin.User;
import com.alertflow.admin.UserAccountService;
import com.alertflow.admin.UserStatus;
import com.alertflow.common.error.Messages;
import com.alertflow.common.time.AppTime;
import com.alertflow.notification.MailService;
import com.alertflow.notification.TelegramSender;

/**
 * FR-4.11.8: saat başı, önümüzdeki 23-24 saat içinde başlayan vardiyaların nöbetçisine e-posta ve (bağlıysa) Telegram
 * hatırlatması. Saatlik pencereler çakışmadığı için her vardiya bir kez bildirilir (PRD 7.11).
 */
@DisallowConcurrentExecution
public class ShiftReminderJob implements Job {

	private final Reminders reminders;

	public ShiftReminderJob(Reminders reminders) {
		this.reminders = reminders;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.reminders.run();
	}

	@Service
	public static class Reminders {

		private static final Logger log = LoggerFactory.getLogger(Reminders.class);

		private final OnCallService onCall;

		private final UserAccountService users;

		private final MailService mail;

		private final TelegramSender telegram;

		private final Messages messages;

		private final Clock clock;

		Reminders(OnCallService onCall, UserAccountService users, MailService mail, TelegramSender telegram,
				Messages messages, Clock clock) {
			this.onCall = onCall;
			this.users = users;
			this.mail = mail;
			this.telegram = telegram;
			this.messages = messages;
			this.clock = clock;
		}

		public void run() {
			Instant now = this.clock.instant();
			Map<Team, List<OnCallCalculator.Segment>> shifts = this.onCall
				.shiftsStartingBetween(now.plus(Duration.ofHours(23)), now.plus(Duration.ofHours(24)));
			shifts.forEach((team, segments) -> segments.forEach(s -> remind(team, s)));
		}

		private void remind(Team team, OnCallCalculator.Segment shift) {
			User user = this.users.findById(shift.userId()).filter(u -> u.getStatus() == UserStatus.ACTIVE).orElse(null);
			if (user == null) {
				return;
			}
			String start = AppTime.display(shift.start());
			String end = AppTime.display(shift.end());
			this.mail.send(user.getEmail(), this.messages.get("mail.shiftReminder.subject", team.getName()), "shift-reminder",
					Map.of("firstName", user.getFirstName(), "teamName", team.getName(), "start", start, "end", end, "link",
							this.mail.link("/nobet")));
			if (user.getTelegramChatId() != null && this.telegram.isConfigured()) {
				try {
					this.telegram.sendText(user.getTelegramChatId(),
							this.messages.get("shiftReminder.telegram", team.getName(), start, end));
				}
				catch (RuntimeException ex) {
					// Hatırlatma en iyi çabayla gider; e-posta zaten gönderildi.
					log.warn("Nöbet hatırlatması Telegram'a gönderilemedi: kullanıcı {}", user.getId(), ex);
				}
			}
		}

	}

	@Configuration(proxyBeanMethods = false)
	static class Schedule {

		@Bean
		JobDetail shiftReminderJob() {
			return JobBuilder.newJob(ShiftReminderJob.class).withIdentity("shift-reminder").storeDurably().build();
		}

		@Bean
		Trigger shiftReminderTrigger(JobDetail shiftReminderJob) {
			return TriggerBuilder.newTrigger()
				.forJob(shiftReminderJob)
				.withIdentity("shift-reminder")
				.withSchedule(CronScheduleBuilder.cronSchedule("0 0 * * * ?")
					.inTimeZone(TimeZone.getTimeZone("Europe/Istanbul"))
					.withMisfireHandlingInstructionDoNothing())
				.build();
		}

	}

}
