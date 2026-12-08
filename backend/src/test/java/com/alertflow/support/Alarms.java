package com.alertflow.support;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Webhook'a Alertmanager (IF-3) ve genel biçimde (IF-4) alarm gönderir. */
public final class Alarms {

	private Alarms() {
	}

	public static String alertmanagerBody(String severity, String status, String fingerprint, String summary) {
		return """
				{"version":"4","groupKey":"{}:{alertname=\\"HighLatency\\"}","status":"%2$s","receiver":"alertflow",
				 "externalURL":"http://alertmanager:9093",
				 "alerts":[{"status":"%2$s","labels":{"alertname":"HighLatency","severity":"%1$s","instance":"api-1:8080"},
				  "annotations":{"summary":"%4$s","description":"p95 > 2s"},"startsAt":"2026-12-21T00:14:00Z",
				  "fingerprint":"%3$s"}]}""".formatted(severity, status, fingerprint, summary);
	}

	public static MvcResult alertmanager(MockMvc mvc, String key, String severity, String status, String fingerprint)
			throws Exception {
		return send(mvc, "/api/v1/webhooks/alertmanager", key,
				alertmanagerBody(severity, status, fingerprint, "Yanıt süresi yüksek"));
	}

	public static MvcResult send(MockMvc mvc, String url, String key, String body) throws Exception {
		return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
			.header("Authorization", "Bearer " + key)
			.content(body)
			.with(r -> {
				r.setRemoteAddr("198.18.0.7");
				return r;
			})).andReturn();
	}

}
