package com.alertflow.admin;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertflow.common.audit.CurrentUserIdProvider;
import com.alertflow.common.config.AlertFlowProperties;

/** {@code /api/v1/admin/services} (PRD 9). */
@RestController
@RequestMapping("/api/v1/admin/services")
class ServiceAdminController {

	private final ServiceAdminService services;

	private final CurrentUserIdProvider currentUser;

	private final String baseUrl;

	ServiceAdminController(ServiceAdminService services, CurrentUserIdProvider currentUser,
			AlertFlowProperties properties) {
		this.services = services;
		this.currentUser = currentUser;
		this.baseUrl = properties.baseUrl();
	}

	record ServiceRequest(
			@NotBlank(message = "{validation.required}") @Size(min = 3, max = 60, message = "{service.nameLength}") String name,
			@Size(max = 500, message = "{validation.max500}") String description,
			@NotNull(message = "{validation.required}") Long teamId,
			@NotNull(message = "{validation.required}") IntegrationType integrationType, boolean showOnStatusPage) {

		ServiceAdminService.ServiceCommand toCommand() {
			return new ServiceAdminService.ServiceCommand(this.name, this.description, this.teamId,
					this.integrationType, this.showOnStatusPage);
		}
	}

	/** {@code key} yalnızca oluşturma ve yenileme yanıtında dolar (FR-4.13.3). */
	record ServiceResponse(long id, String name, String description, long teamId, String teamName,
			IntegrationType integrationType, boolean showOnStatusPage, boolean active, ServiceStatus status,
			String keyHint, String webhookUrl, String key) {
	}

	@GetMapping
	List<ServiceResponse> list() {
		return this.services.list().stream().map(s -> response(s, null)).toList();
	}

	@GetMapping("/{id}")
	ServiceResponse get(@PathVariable long id) {
		return response(this.services.get(id), null);
	}

	@PostMapping
	ServiceResponse create(@Valid @RequestBody ServiceRequest body) {
		ServiceAdminService.WithKey created = this.services.create(body.toCommand(), actor());
		return response(created.service(), created.key());
	}

	@PatchMapping("/{id}")
	ServiceResponse update(@PathVariable long id, @Valid @RequestBody ServiceRequest body) {
		return response(this.services.update(id, body.toCommand(), actor()), null);
	}

	@PostMapping("/{id}/rotate-key")
	ServiceResponse rotateKey(@PathVariable long id) {
		ServiceAdminService.WithKey rotated = this.services.rotateKey(id, actor());
		return response(rotated.service(), rotated.key());
	}

	@PostMapping("/{id}/deactivate")
	ServiceResponse deactivate(@PathVariable long id) {
		return response(this.services.setActive(id, false, actor()), null);
	}

	@PostMapping("/{id}/activate")
	ServiceResponse activate(@PathVariable long id) {
		return response(this.services.setActive(id, true, actor()), null);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable long id) {
		this.services.delete(id, actor());
		return ResponseEntity.noContent().build();
	}

	private ServiceResponse response(MonitoredService s, String key) {
		String path = s.getIntegrationType() == IntegrationType.ALERTMANAGER ? "/api/v1/webhooks/alertmanager"
				: "/api/v1/webhooks/generic";
		return new ServiceResponse(s.getId(), s.getName(), s.getDescription(), s.getTeam().getId(),
				s.getTeam().getName(), s.getIntegrationType(), s.isShowOnStatusPage(), s.isActive(), s.getStatus(),
				s.getKeyHint(), this.baseUrl + path, key);
	}

	private long actor() {
		return this.currentUser.currentUserId().orElseThrow();
	}

}
