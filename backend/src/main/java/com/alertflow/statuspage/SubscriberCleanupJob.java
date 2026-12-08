package com.alertflow.statuspage;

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

/** FR-4.10.3: 24 saatte onaylanmayan abonelikleri saatte bir siler. */
@DisallowConcurrentExecution
public class SubscriberCleanupJob implements Job {

	private final SubscriptionService subscriptions;

	public SubscriberCleanupJob(SubscriptionService subscriptions) {
		this.subscriptions = subscriptions;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.subscriptions.deleteExpiredUnconfirmed();
	}

	@Configuration(proxyBeanMethods = false)
	static class Schedule {

		@Bean
		JobDetail subscriberCleanupJob() {
			return JobBuilder.newJob(SubscriberCleanupJob.class).withIdentity("subscriber-cleanup").storeDurably().build();
		}

		@Bean
		Trigger subscriberCleanupTrigger(JobDetail subscriberCleanupJob) {
			return TriggerBuilder.newTrigger()
				.forJob(subscriberCleanupJob)
				.withIdentity("subscriber-cleanup")
				.withSchedule(SimpleScheduleBuilder.repeatHourlyForever())
				.build();
		}

	}

}
