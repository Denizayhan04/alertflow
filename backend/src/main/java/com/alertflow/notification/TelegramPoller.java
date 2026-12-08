package com.alertflow.notification;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import com.alertflow.common.config.AlertFlowProperties;

/**
 * {@code getUpdates} long polling (IF-5, PRD 16): tek iş parçacığı, açılışta {@code deleteWebhook},
 * {@code offset = son update_id + 1}, kapanışta durur. Token yoksa çalışmaz.
 */
@Component
class TelegramPoller implements SmartLifecycle {

	private static final Logger log = LoggerFactory.getLogger(TelegramPoller.class);

	private final AlertFlowProperties properties;

	private final TelegramSender sender;

	private final TelegramUpdateHandler handler;

	private volatile boolean running;

	private Thread thread;

	TelegramPoller(AlertFlowProperties properties, TelegramSender sender, TelegramUpdateHandler handler) {
		this.properties = properties;
		this.sender = sender;
		this.handler = handler;
	}

	@Override
	public void start() {
		if (!this.properties.telegram().enabled() || !(this.sender instanceof TelegramBotApi api)) {
			return;
		}
		this.running = true;
		this.thread = Thread.ofPlatform().name("telegram-poller").daemon().start(() -> poll(api));
		log.info("Telegram long polling başladı");
	}

	private void poll(TelegramBotApi api) {
		long offset = 0;
		boolean webhookDeleted = false;
		while (this.running) {
			try {
				if (!webhookDeleted) {
					api.deleteWebhook();
					webhookDeleted = true;
				}
				for (JsonNode update : api.getUpdates(offset)) {
					offset = update.path("update_id").asLong() + 1;
					try {
						this.handler.handle(update);
					}
					catch (RuntimeException ex) {
						log.error("Telegram güncellemesi işlenemedi", ex);
					}
				}
			}
			catch (RuntimeException ex) {
				if (!this.running) {
					return;
				}
				log.warn("Telegram getUpdates başarısız, 5 sn sonra yeniden: {}", ex.getMessage());
				sleep(Duration.ofSeconds(5));
			}
		}
	}

	private void sleep(Duration duration) {
		try {
			Thread.sleep(duration);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			this.running = false;
		}
	}

	@Override
	public void stop() {
		this.running = false;
		if (this.thread != null) {
			this.thread.interrupt();
		}
	}

	@Override
	public boolean isRunning() {
		return this.running;
	}

}
