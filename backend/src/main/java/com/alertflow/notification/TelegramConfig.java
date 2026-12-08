package com.alertflow.notification;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.Messages;

/** Token varsa Bot API istemcisi, yoksa Telegram kapalı (PRD 6.6). */
@Configuration(proxyBeanMethods = false)
class TelegramConfig {

	@Bean
	TelegramSender telegramSender(AlertFlowProperties properties, Messages messages) {
		return properties.telegram().enabled()
				? new TelegramBotApi(properties.telegram().botToken(), messages.get("telegram.ackButton"))
				: new NoopTelegramSender();
	}

}
