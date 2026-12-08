package com.alertflow.common.error;

import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * Türkçe mesaj kaynağına erişim (OR-8, OR-10).
 */
@Component
public class Messages {

	public static final Locale TR = Locale.forLanguageTag("tr-TR");

	private final MessageSource messageSource;

	public Messages(MessageSource messageSource) {
		this.messageSource = messageSource;
	}

	public String get(String key, Object... args) {
		return this.messageSource.getMessage(key, args, key, TR);
	}

}
