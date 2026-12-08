package com.alertflow.escalation;

import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;

/** PRD 6.5 EscalationJob(incident, level, attempt). */
public class EscalationJob implements Job {

	private final EscalationService escalation;

	public EscalationJob(EscalationService escalation) {
		this.escalation = escalation;
	}

	@Override
	public void execute(JobExecutionContext context) {
		JobDataMap data = context.getMergedJobDataMap();
		this.escalation.runLevel(data.getLong("incidentId"), data.getInt("level"), data.getInt("attempt"));
	}

}
