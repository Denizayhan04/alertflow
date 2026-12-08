package com.alertflow.common.retention;

import java.util.TimeZone;

import org.quartz.CronScheduleBuilder;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** PRD 11.5: saklama süresi dolan verileri her gece 02:00'de (Europe/Istanbul) temizler. */
@DisallowConcurrentExecution
public class RetentionJob implements Job {

	private final RetentionService retention;

	public RetentionJob(RetentionService retention) {
		this.retention = retention;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.retention.run();
	}

	@Configuration(proxyBeanMethods = false)
	static class Schedule {

		@Bean
		JobDetail retentionJob() {
			return JobBuilder.newJob(RetentionJob.class).withIdentity("retention").storeDurably().build();
		}

		@Bean
		Trigger retentionTrigger(JobDetail retentionJob) {
			return TriggerBuilder.newTrigger()
				.forJob(retentionJob)
				.withIdentity("retention")
				.withSchedule(CronScheduleBuilder.dailyAtHourAndMinute(2, 0)
					.inTimeZone(TimeZone.getTimeZone("Europe/Istanbul"))
					.withMisfireHandlingInstructionFireAndProceed())
				.build();
		}

	}

}
