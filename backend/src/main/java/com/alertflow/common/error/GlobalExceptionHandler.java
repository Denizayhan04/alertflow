package com.alertflow.common.error;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.alertflow.common.audit.AuditAction;
import com.alertflow.common.audit.AuditService;

/**
 * Tüm REST hatalarını IF-11 gövdesine çevirir. Yanıtta yığın izi, SQL hatası veya istisna sınıfı adı olmaz (UI-5).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final SecureRandom RANDOM = new SecureRandom();

	private final Messages messages;

	private final AuditService auditService;

	public GlobalExceptionHandler(Messages messages, AuditService auditService) {
		this.messages = messages;
		this.auditService = auditService;
	}

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ApiError> handleApi(ApiException ex, HttpServletRequest request) {
		if (ex.code() == ErrorCode.YETKISIZ) {
			// Servis katmanındaki alan kontrolü reddetti (FR-4.1.6, 4.1-A3).
			this.auditService.recordCurrent(AuditAction.ACCESS_DENIED, request, "REQUEST",
					request.getMethod() + " " + request.getRequestURI());
		}
		Map<String, String> fields = new LinkedHashMap<>();
		ex.fieldErrors().forEach((field, key) -> fields.put(field, this.messages.get(key)));
		return respond(new ApiError(ex.code(), this.messages.get(ex.messageKey(), ex.messageArgs()), fields, null,
				ex.detail()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> fields = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			fields.putIfAbsent(error.getField(), error.getDefaultMessage());
		}
		return respond(new ApiError(ErrorCode.DOGRULAMA_HATASI, this.messages.get("error.validation"), fields, null,
				null));
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class })
	ResponseEntity<ApiError> handleUnreadable(Exception ex) {
		return respond(ApiError.of(ErrorCode.DOGRULAMA_HATASI, this.messages.get("error.malformedBody")));
	}

	@ExceptionHandler(AuthorizationDeniedException.class)
	ResponseEntity<ApiError> handleDenied(AuthorizationDeniedException ex, HttpServletRequest request) {
		this.auditService.recordCurrent(AuditAction.ACCESS_DENIED, request, "REQUEST",
				request.getMethod() + " " + request.getRequestURI());
		return respond(ApiError.of(ErrorCode.YETKISIZ, this.messages.get("error.forbidden")));
	}

	@ExceptionHandler({ NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class })
	ResponseEntity<ApiError> handleNotFound(Exception ex) {
		return respond(ApiError.of(ErrorCode.BULUNAMADI, this.messages.get("error.notFound")));
	}

	@ExceptionHandler({ CannotGetJdbcConnectionException.class, CannotCreateTransactionException.class,
			DataAccessResourceFailureException.class })
	ResponseEntity<ApiError> handleDatabaseDown(Exception ex) {
		log.error("Veritabanına erişilemiyor", ex);
		return respond(ApiError.of(ErrorCode.SERVIS_KULLANILAMIYOR, this.messages.get("error.serviceUnavailable")));
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> handleUnexpected(Exception ex) {
		String errorId = HexFormat.of().formatHex(randomBytes(3));
		log.error("Beklenmeyen hata, hataKimligi={}", errorId, ex);
		return respond(new ApiError(ErrorCode.SUNUCU_HATASI, this.messages.get("error.server"), Map.of(), errorId,
				null));
	}

	private static ResponseEntity<ApiError> respond(ApiError body) {
		return ResponseEntity.status(body.kod().status()).body(body);
	}

	private static byte[] randomBytes(int n) {
		byte[] bytes = new byte[n];
		RANDOM.nextBytes(bytes);
		return bytes;
	}

}
