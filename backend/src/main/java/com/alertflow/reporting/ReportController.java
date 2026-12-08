package com.alertflow.reporting;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.CurrentUserIdProvider;
import com.alertflow.reporting.ReportService.ReportInput;
import com.alertflow.reporting.ReportService.ReportView;

/** Olay raporu uçları (PRD 9). Yetki ayrıntısı servistedir (BR-1). */
@RestController
@RequestMapping("/api/v1/incidents/{number}/report")
class ReportController {

	private final ReportService reports;

	private final ReportPdfRenderer pdf;

	private final CurrentUserIdProvider currentUser;

	ReportController(ReportService reports, ReportPdfRenderer pdf, CurrentUserIdProvider currentUser) {
		this.reports = reports;
		this.pdf = pdf;
		this.currentUser = currentUser;
	}

	private long me() {
		return this.currentUser.currentUserId().orElseThrow();
	}

	@PostMapping
	ReportView create(@PathVariable long number) {
		return this.reports.create(number, me());
	}

	@GetMapping
	ReportView get(@PathVariable long number) {
		return this.reports.get(number, me());
	}

	@PutMapping
	ReportView save(@PathVariable long number, @RequestBody ReportInput body) {
		return this.reports.save(number, me(), body);
	}

	@PostMapping("/publish")
	ReportView publish(@PathVariable long number, @RequestBody ReportInput body) {
		return this.reports.publish(number, me(), body);
	}

	@GetMapping("/pdf")
	ResponseEntity<byte[]> pdf(@PathVariable long number) {
		ReportView view = this.reports.published(number, me());
		String fileName = view.incident().displayNumber() + "-olay-raporu.pdf";
		return ResponseEntity.ok()
			.contentType(MediaType.APPLICATION_PDF)
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString())
			.body(this.pdf.render(view));
	}

}
