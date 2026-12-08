package com.alertflow.escalation;

import org.quartz.DateBuilder;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.ObjectAlreadyExistsException;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.TriggerBuilder;
import org.quartz.impl.matchers.GroupMatcher;
import org.springframework.stereotype.Component;

/**
 * Olayın Quartz işleri {@code incident-{id}} grubunda (PRD 6.5); iptal grubu silmektir. Job data yalnızca sayılardır.
 * Tetikleme zamanı Quartz'ın kendi saatine göre "şimdi + gecikme"dir; Quartz enjekte edilen Clock'u kullanamaz.
 */
@Component
class EscalationScheduler {

	private final Scheduler scheduler;

	EscalationScheduler(Scheduler scheduler) {
		this.scheduler = scheduler;
	}

	void scheduleLevel(long incidentId, int level, int attempt, long delaySeconds) {
		schedule(EscalationJob.class, "escalation-" + level + "-" + attempt, incidentId, level, attempt, delaySeconds);
	}

	void scheduleFinalize(long incidentId, long delaySeconds) {
		schedule(FinalizeUnansweredJob.class, "finalize", incidentId, 0, 0, delaySeconds);
	}

	/** FR-4.2.10, FR-4.4.6, FR-4.6.7: olayın bekleyen tüm işlerini siler. */
	void cancel(long incidentId) {
		try {
			this.scheduler.deleteJobs(
					this.scheduler.getJobKeys(GroupMatcher.jobGroupEquals(group(incidentId))).stream().toList());
		}
		catch (SchedulerException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private void schedule(Class<? extends Job> type, String name, long incidentId, int level, int attempt,
			long delaySeconds) {
		JobDetail job = JobBuilder.newJob(type)
			.withIdentity(name, group(incidentId))
			.usingJobData("incidentId", incidentId)
			.usingJobData("level", level)
			.usingJobData("attempt", attempt)
			.build();
		try {
			this.scheduler.scheduleJob(job, TriggerBuilder.newTrigger()
				.forJob(job)
				.startAt(DateBuilder.futureDate((int) delaySeconds, DateBuilder.IntervalUnit.SECOND))
				.withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
				.build());
		}
		catch (ObjectAlreadyExistsException ex) {
			// Aynı (olay, kademe, deneme) işi zaten zamanlanmış: idempotent (PRD 6.5).
		}
		catch (SchedulerException ex) {
			throw new IllegalStateException(ex);
		}
	}

	static String group(long incidentId) {
		return "incident-" + incidentId;
	}

}
