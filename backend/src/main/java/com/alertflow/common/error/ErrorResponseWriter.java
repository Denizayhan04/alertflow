package com.alertflow.common.error;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Filtre katmanında (Spring Security) IF-11 hata gövdesi yazar.
 */
@Component
public class ErrorResponseWriter {

	private final JsonMapper jsonMapper;

	private final Messages messages;

	public ErrorResponseWriter(JsonMapper jsonMapper, Messages messages) {
		this.jsonMapper = jsonMapper;
		this.messages = messages;
	}

	public void write(HttpServletResponse response, ErrorCode code, String messageKey) throws IOException {
		response.setStatus(code.status().value());
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		this.jsonMapper.writeValue(response.getOutputStream(), ApiError.of(code, this.messages.get(messageKey)));
	}

}
