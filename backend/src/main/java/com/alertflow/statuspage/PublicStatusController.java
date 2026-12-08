package com.alertflow.statuspage;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/v1/public/status}: giriş gerektirmez (FR-4.9.1). */
@RestController
class PublicStatusController {

	private final StatusPageService statusPage;

	PublicStatusController(StatusPageService statusPage) {
		this.statusPage = statusPage;
	}

	@GetMapping("/api/v1/public/status")
	StatusPageService.Status status() {
		return this.statusPage.status();
	}

}
