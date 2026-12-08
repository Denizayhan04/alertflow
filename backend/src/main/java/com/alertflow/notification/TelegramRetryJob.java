package com.alertflow.notification;

import org.quartz.Job;
import org.quartz.JobExecutionContext;

/** Telegram hatasında 10, 30 ve 60 sn sonraki yeniden denemeler (FR-4.3.8). Job data: notificationId, retryIndex. */
public class TelegramRetryJob implements Job {

	private final NotificationService notifications;

	public TelegramRetryJob(NotificationService notifications) {
		this.notifications = notifications;
	}

	@Override
	public void execute(JobExecutionContext context) {
		this.notifications.retryTelegram(context.getMergedJobDataMap().getLong("notificationId"),
				context.getMergedJobDataMap().getInt("retryIndex"));
	}

}
