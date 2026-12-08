package com.alertflow.escalation;

import org.quartz.Job;
import org.quartz.JobExecutionContext;

/** PRD 6.5 FinalizeUnansweredJob(incident). */
public class FinalizeUnansweredJob implements Job {

	private final EscalationService escalation;

	public FinalizeUnansweredJob(EscalationService escalation) {
		this.escalation = escalation;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.escalation.finalizeUnanswered(context.getMergedJobDataMap().getLong("incidentId"));
	}

}
