package com.alertflow.webhook;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.incident.IncidentService.AlertInput;
import com.alertflow.incident.Severity;

/** Alertmanager (IF-3) ve genel biçim (IF-4) gövdelerini alarmlara çevirir; şema hatası 400 ve alan listesi (FR-4.2.13). */
final class AlertParser {

	private AlertParser() {
	}

	static List<AlertInput> alertmanager(String body, JsonMapper json) {
		JsonNode root = read(body, json);
		Map<String, String> errors = new LinkedHashMap<>();
		JsonNode alerts = root.path("alerts");
		if (!alerts.isArray() || alerts.isEmpty()) {
			throw invalid(Map.of("alerts", "webhook.alerts"));
		}
		String topStatus = text(root, "status");
		List<AlertInput> result = new ArrayList<>();
		for (int i = 0; i < alerts.size(); i++) {
			JsonNode alert = alerts.get(i);
			String prefix = "alerts[" + i + "].";
			String fingerprint = text(alert, "fingerprint");
			if (fingerprint == null || fingerprint.isBlank()) {
				errors.put(prefix + "fingerprint", "webhook.required");
			}
			else if (fingerprint.length() > 200) {
				errors.put(prefix + "fingerprint", "webhook.max200");
			}
			String title = text(alert.path("annotations"), "summary");
			if (title == null || title.isBlank()) {
				title = text(alert.path("labels"), "alertname");
			}
			if (title == null || title.isBlank()) {
				errors.put(prefix + "labels.alertname", "webhook.required");
			}
			String status = text(alert, "status") != null ? text(alert, "status") : topStatus;
			if (!"firing".equals(status) && !"resolved".equals(status)) {
				errors.put(prefix + "status", "webhook.status");
			}
			if (errors.isEmpty()) {
				ObjectNode raw = ((ObjectNode) alert).deepCopy();
				for (String field : List.of("receiver", "groupKey", "externalURL")) {
					if (root.has(field)) {
						raw.set(field, root.get(field));
					}
				}
				result.add(new AlertInput(fingerprint, truncate(title), alertmanagerSeverity(alert), "firing".equals(status),
						json.writeValueAsString(raw)));
			}
		}
		if (!errors.isEmpty()) {
			throw invalid(errors);
		}
		return result;
	}

	static List<AlertInput> generic(String body, JsonMapper json) {
		JsonNode root = read(body, json);
		Map<String, String> errors = new LinkedHashMap<>();
		String dedupKey = required(root, "dedupKey", 200, errors);
		String title = required(root, "title", 200, errors);
		String severity = text(root, "severity");
		if (severity == null || !List.of("critical", "warning", "info").contains(severity)) {
			errors.put("severity", "webhook.severity");
		}
		String status = text(root, "status");
		if (!"firing".equals(status) && !"resolved".equals(status)) {
			errors.put("status", "webhook.status");
		}
		String description = text(root, "description");
		if (description != null && description.length() > 2000) {
			errors.put("description", "webhook.max2000");
		}
		if (!errors.isEmpty()) {
			throw invalid(errors);
		}
		return List.of(new AlertInput(dedupKey, title, Severity.valueOf(severity.toUpperCase(Locale.ROOT)),
				"firing".equals(status), body));
	}

	/** D8: {@code severity} yoksa veya tanınmıyorsa WARNING. */
	private static Severity alertmanagerSeverity(JsonNode alert) {
		String value = text(alert.path("labels"), "severity");
		return switch (value == null ? "" : value.toLowerCase(Locale.ROOT)) {
			case "critical" -> Severity.CRITICAL;
			case "info" -> Severity.INFO;
			default -> Severity.WARNING;
		};
	}

	private static String required(JsonNode root, String field, int max, Map<String, String> errors) {
		String value = text(root, field);
		if (value == null || value.isBlank()) {
			errors.put(field, "webhook.required");
		}
		else if (value.length() > max) {
			errors.put(field, "webhook.max200");
		}
		return value;
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node.get(field);
		return (value != null && value.isString()) ? value.stringValue() : null;
	}

	private static String truncate(String title) {
		return title.length() > 200 ? title.substring(0, 200) : title;
	}

	private static JsonNode read(String body, JsonMapper json) {
		try {
			JsonNode root = json.readTree(body == null ? "" : body);
			if (root == null || !root.isObject()) {
				throw invalid(Map.of());
			}
			return root;
		}
		catch (JacksonException ex) {
			throw invalid(Map.of());
		}
	}

	private static ApiException invalid(Map<String, String> fields) {
		return new ApiException(ErrorCode.DOGRULAMA_HATASI, "webhook.invalidBody", fields, null);
	}

}
