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

	private final transient Object[] messageArgs;

	public ApiException(ErrorCode code, String messageKey) {
		this(code, messageKey, Map.of(), null);
	}

	public ApiException(ErrorCode code, String messageKey, Map<String, String> fieldErrors, Object detail) {
		this(code, messageKey, fieldErrors, detail, new Object[0]);
	}

	/** Mesaj argümanlı hata; ör. "OLY-142, Ayşe Y. tarafından üstlenildi (03:15)." */
	public ApiException(ErrorCode code, String messageKey, Map<String, String> fieldErrors, Object detail,
			Object... messageArgs) {
		super(code + ": " + messageKey);
		this.code = code;
		this.messageKey = messageKey;
		this.fieldErrors = fieldErrors;
		this.detail = detail;
		this.messageArgs = messageArgs;
	}

	/** 400: tek alan hatası (UI-4). */
	public static ApiException field(String field, String messageKey) {
		return new ApiException(ErrorCode.DOGRULAMA_HATASI, "error.validation", Map.of(field, messageKey), null);
	}

	public static ApiException conflict(String messageKey) {
		return new ApiException(ErrorCode.DURUM_CATISMASI, messageKey);
	}

	public static ApiException conflict(String messageKey, Object detail) {
		return new ApiException(ErrorCode.DURUM_CATISMASI, messageKey, Map.of(), detail);
	}

	public static ApiException notFound() {
		return new ApiException(ErrorCode.BULUNAMADI, "error.notFound");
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

	public Object[] messageArgs() {
		return this.messageArgs;
	}

	public Object detail() {
		return this.detail;
	}

}
