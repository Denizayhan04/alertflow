package com.alertflow.common.error;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Hata gövdesi (IF-11). Alan adları Türkçedir. {@code detay} yalnızca 409 gibi ek veri gereken durumlarda dolar.
 */
public record ApiError(
		ErrorCode kod,
		String mesaj,
		Map<String, String> alanlar,
		String hataKimligi,
		@JsonInclude(JsonInclude.Include.NON_NULL) Object detay) {

	public static ApiError of(ErrorCode kod, String mesaj) {
		return new ApiError(kod, mesaj, Map.of(), null, null);
	}

}
