package com.alertflow.common.error;

import java.util.Map;

/**
 * İş kuralı hatası. Mesaj, {@code i18n/messages.properties} anahtarıdır.
 */
public class ApiException extends RuntimeException {

	private final ErrorCode code;

	private final String messageKey;

	private final Map<String, String> fieldErrors;

	private final transient Object detail;

	public ApiException(ErrorCode code, String messageKey) {
		this(code, messageKey, Map.of(), null);
	}

	public ApiException(ErrorCode code, String messageKey, Map<String, String> fieldErrors, Object detail) {
		super(code + ": " + messageKey);
		this.code = code;
		this.messageKey = messageKey;
		this.fieldErrors = fieldErrors;
		this.detail = detail;
	}

	public ErrorCode code() {
		return this.code;
	}

	public String messageKey() {
		return this.messageKey;
	}

	/** Alan adı → mesaj anahtarı. */
	public Map<String, String> fieldErrors() {
		return this.fieldErrors;
	}

	public Object detail() {
		return this.detail;
	}

}
