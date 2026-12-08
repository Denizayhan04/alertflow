package com.alertflow.common.error;

import org.springframework.http.HttpStatus;

/**
 * Hata kodları ve HTTP karşılıkları (PRD 7.17, IF-11).
 */
public enum ErrorCode {

	DOGRULAMA_HATASI(HttpStatus.BAD_REQUEST),
	KIMLIK_DOGRULAMA_HATASI(HttpStatus.UNAUTHORIZED),
	GECERSIZ_ANAHTAR(HttpStatus.UNAUTHORIZED),
	HESAP_KILITLI(HttpStatus.UNAUTHORIZED),
	YETKISIZ(HttpStatus.FORBIDDEN),
	BULUNAMADI(HttpStatus.NOT_FOUND),
	DURUM_CATISMASI(HttpStatus.CONFLICT),
	SURESI_DOLDU(HttpStatus.GONE),
	ISTEK_SINIRI(HttpStatus.TOO_MANY_REQUESTS),
	SERVIS_KULLANILAMIYOR(HttpStatus.SERVICE_UNAVAILABLE),
	SUNUCU_HATASI(HttpStatus.INTERNAL_SERVER_ERROR);

	private final HttpStatus status;

	ErrorCode(HttpStatus status) {
		this.status = status;
	}

	public HttpStatus status() {
		return this.status;
	}

}
