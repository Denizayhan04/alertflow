package com.alertflow.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.validation.constraints.NotBlank;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.admin.User;

/** Etkinleştirme uçları (PRD 9). Yeniden gönderme yolu /admin altında olduğu için yalnızca SA erişir. */
@RestController
class ActivationController {

	private final ActivationService activation;

	private final String kvkkText;

	ActivationController(ActivationService activation) throws IOException {
		this.activation = activation;
		this.kvkkText = new ClassPathResource("kvkk/calisan-aydinlatma-metni.txt").getContentAsString(StandardCharsets.UTF_8);
	}

	record ActivationInfo(String firstName, String email, String kvkkText) {
	}

	record ActivationRequest(@NotBlank String token, String password, boolean kvkkAccepted) {
	}

	@GetMapping("/api/v1/public/activation/{token}")
	ActivationInfo info(@PathVariable String token) {
		User user = this.activation.check(token);
		return new ActivationInfo(user.getFirstName(), user.getEmail(), this.kvkkText);
	}

	@PostMapping("/api/v1/public/activation")
	ResponseEntity<Void> activate(@RequestBody ActivationRequest body) {
		this.activation.activate(body.token(), body.password(), body.kvkkAccepted());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/v1/admin/users/{id}/resend-activation")
	ResponseEntity<Void> resend(@PathVariable long id) {
		this.activation.resend(id);
		return ResponseEntity.noContent().build();
	}

}
