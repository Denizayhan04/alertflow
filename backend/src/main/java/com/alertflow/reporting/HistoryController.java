package com.alertflow.reporting;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.incident.IncidentStatus;
import com.alertflow.incident.Severity;

/** Olay geçmişi uçları (PRD 9). Yalnızca SA ve SUP (SecurityConfig: /api/v1/history/**). */
@RestController
@RequestMapping("/api/v1/history")
class HistoryController {

	private final HistoryService history;

	HistoryController(HistoryService history) {
		this.history = history;
	}

	@GetMapping("/incidents")
	HistoryService.IncidentPage incidents(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) Long serviceId, @RequestParam(required = false) Long teamId,
			@RequestParam(required = false) Severity severity, @RequestParam(required = false) IncidentStatus status,
			@RequestParam(defaultValue = "0") int page) {
		return this.history.list(this.history.range(from, to), serviceId, teamId, severity, status, page);
	}

	@GetMapping("/summary")
	HistoryService.Summary summary(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) Long serviceId, @RequestParam(required = false) Long teamId,
			@RequestParam(required = false) Severity severity, @RequestParam(required = false) IncidentStatus status) {
		return this.history.summary(this.history.range(from, to), serviceId, teamId, severity, status);
	}

	@GetMapping("/on-call-load")
	List<HistoryService.Load> onCallLoad(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return this.history.onCallLoad(this.history.range(from, to));
	}

}
