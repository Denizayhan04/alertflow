package com.alertflow.statuspage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.ClientIp;

/** Abonelik uçları (PRD 9). {@code /notice} PRD listesinde yok: formun aydınlatma metni ve servis seçenekleri. */
@RestController
@RequestMapping("/api/v1/public/subscriptions")
class SubscriptionController {

	private final SubscriptionService subscriptions;

	private final String kvkkText;

	SubscriptionController(SubscriptionService subscriptions) throws IOException {
		this.subscriptions = subscriptions;
		this.kvkkText = new ClassPathResource("kvkk/abone-aydinlatma-metni.txt").getContentAsString(StandardCharsets.UTF_8);
	}

	record Notice(String kvkkText, List<SubscriptionService.ServiceOption> services) {
	}

	record SubscribeRequest(String email, boolean allServices, List<Long> serviceIds, boolean kvkkAccepted) {
	}

	record ConfirmRequest(String token) {
	}

	@GetMapping("/notice")
	Notice notice() {
		return new Notice(this.kvkkText, this.subscriptions.serviceOptions());
	}

	@PostMapping
	ResponseEntity<Void> subscribe(@RequestBody SubscribeRequest body, HttpServletRequest request) {
		this.subscriptions.subscribe(body.email(), body.allServices(), body.serviceIds(), body.kvkkAccepted(),
				ClientIp.of(request));
		return ResponseEntity.status(HttpStatus.ACCEPTED).build();
	}

	@PostMapping("/confirm")
	ResponseEntity<Void> confirm(@RequestBody ConfirmRequest body) {
		this.subscriptions.confirm(body.token());
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/unsubscribe/{token}")
	SubscriptionService.UnsubscribeInfo unsubscribeInfo(@PathVariable String token) {
		return this.subscriptions.unsubscribeInfo(token);
	}

	/** Sayfadaki düğme ve e-posta istemcisinin tek tıklamalı isteği (List-Unsubscribe-Post) buraya gelir. */
	@PostMapping("/unsubscribe/{token}")
	ResponseEntity<Void> unsubscribe(@PathVariable String token) {
		this.subscriptions.unsubscribe(token);
		return ResponseEntity.noContent().build();
	}

}
