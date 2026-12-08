package com.alertflow.incident;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.CurrentUserIdProvider;

/**
 * {@code /api/v1/incidents} (PRD 9). URL'de olay numarası kullanılır, iç id dışarı verilmez. Alan düzeyindeki yetki
 * (FR-4.4.8, FR-4.5.2, FR-4.6.2) servistedir.
 */
@RestController
@RequestMapping("/api/v1/incidents")
class IncidentController {

	private final IncidentActionService actions;

	private final CurrentUserIdProvider currentUser;

	IncidentController(IncidentActionService actions, CurrentUserIdProvider currentUser) {
		this.actions = actions;
		this.currentUser = currentUser;
	}

	@GetMapping
	IncidentActionService.PageResult<IncidentActionService.ListItem> list(
			@RequestParam(defaultValue = "all") String filter, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "25") int size) {
		return this.actions.list(filter, page, size, me());
	}

	@GetMapping("/{number}")
	IncidentActionService.Detail detail(@PathVariable long number) {
		return this.actions.detail(number, me());
	}

	@PostMapping("/{number}/acknowledge")
	IncidentActionService.Detail acknowledge(@PathVariable long number) {
		this.actions.acknowledge(number, me());
		return this.actions.detail(number, me());
	}

	@PostMapping("/{number}/updates/preview")
	IncidentActionService.Preview preview(@PathVariable long number,
			@RequestBody IncidentActionService.UpdateCommand body) {
		return this.actions.preview(number, me(), body);
	}

	@PostMapping("/{number}/updates")
	IncidentActionService.Detail update(@PathVariable long number,
			@RequestBody IncidentActionService.UpdateCommand body) {
		this.actions.update(number, me(), body);
		return this.actions.detail(number, me());
	}

	@PostMapping("/{number}/close")
	IncidentActionService.Detail close(@PathVariable long number, @RequestBody IncidentActionService.CloseCommand body) {
		this.actions.close(number, me(), body);
		return this.actions.detail(number, me());
	}

	private long me() {
		return this.currentUser.currentUserId().orElseThrow();
	}

}

/** {@code /api/v1/public/ack/{token}}: e-postadaki üstlenme bağlantısı (4.4-A1, S8). GET durum değiştirmez. */
@RestController
@RequestMapping("/api/v1/public/ack")
class PublicAckController {

	private final IncidentActionService actions;

	PublicAckController(IncidentActionService actions) {
		this.actions = actions;
	}

	record AckResult(long number, String displayNumber) {
	}

	@GetMapping("/{token}")
	IncidentActionService.AckInfo peek(@PathVariable String token) {
		return this.actions.peek(token);
	}

	@PostMapping("/{token}")
	ResponseEntity<AckResult> acknowledge(@PathVariable String token) {
		long number = this.actions.acknowledgeByToken(token, "EMAIL", null);
		return ResponseEntity.ok(new AckResult(number, "OLY-" + number));
	}

}
