package com.alertflow.notification;

import org.quartz.Job;
import org.quartz.JobExecutionContext;

/** SMTP hatasında 60 sn sonraki tek yeniden deneme (PRD 6.6, D12). Job data: {@code notificationId}. */
public class EmailRetryJob implements Job {

	private final NotificationService notifications;

	public EmailRetryJob(NotificationService notifications) {
		this.notifications = notifications;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.notifications.retryEmail(context.getMergedJobDataMap().getLong("notificationId"));
	}

}
