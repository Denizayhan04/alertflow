package com.alertflow.statuspage;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.admin.ServiceStatus;
import com.alertflow.escalation.PolicyService;
import com.alertflow.incident.IncidentActionService;
import com.alertflow.incident.IncidentStatus;
import com.alertflow.support.Alarms;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Durum sayfası (UC-7, PRD 7.9): S10 ve S11'in durum sayfası kısmı, FR-4.9.2, FR-4.9.5, FR-4.9.6. Anonim istek.
 */
@IntegrationTest
class StatusPageIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	ServiceAdminService services;

	@Autowired
	PolicyService policies;

	@Autowired
	IncidentActionService actions;

	@Autowired
	StatusPageService statusPage;

	@Autowired
	MutableClock clock;

	long admin;

	long emre;

	String key;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.statusPage.evict();
		this.admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.data.rename(this.emre, "Emre", "Kaya");
		long team = this.data.team("Backend", this.emre);
		this.data.rotation(team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey visible = this.services.create(new ServiceAdminService.ServiceCommand("Sipariş API",
				null, team, IntegrationType.ALERTMANAGER, true), this.admin);
		this.key = visible.key();
		this.policies.update(visible.service().getId(), 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true,
				this.admin);
		this.services.create(new ServiceAdminService.ServiceCommand("Gizli İç Servis", null, team,
				IntegrationType.ALERTMANAGER, false), this.admin);
		long inactive = this.services.create(new ServiceAdminService.ServiceCommand("Eski Servis", null, team,
				IntegrationType.ALERTMANAGER, true), this.admin).service().getId();
		this.services.setActive(inactive, false, this.admin);
	}

	private String status() throws Exception {
		this.statusPage.evict();
		MvcResult r = this.mvc.perform(MockMvcRequestBuilders.get("/api/v1/public/status")).andReturn();
		assertThat(r.getResponse().getStatus()).isEqualTo(200);
		return r.getResponse().getContentAsString();
	}

	@Test
	@DisplayName("FR-4.9.1-6 S10 süren olay aşama ve kamuya açık mesajla görünür; başlık, iç not, ad ve gizli/pasif servis görünmez")
	void ongoingIncident() throws Exception {
		assertThat(status()).contains("\"overallText\":\"Tüm servisler çalışıyor\"")
			.contains("\"recent\":[]")
			.doesNotContain("Gizli İç Servis")
			.doesNotContain("Eski Servis");

		Alarms.alertmanager(this.mvc, this.key, "critical", "firing", "fp-1");
		assertThat(status()).contains("\"overallStatus\":\"MAJOR_OUTAGE\"")
			.contains("\"overallText\":\"1 serviste kesinti var\"")
			.contains("\"stage\":\"Sorun tespit edildi\"");

		this.actions.acknowledge(1, this.emre);
		this.actions.update(1, this.emre, new IncidentActionService.UpdateCommand(IncidentStatus.IDENTIFIED,
				ServiceStatus.PARTIAL_OUTAGE, "GİZLİ İÇ NOT: db-1 şifresi değişti", "Neden belirlendi, düzeltme uygulanıyor.",
				false));
		String body = status();
		assertThat(body).contains("{\"name\":\"Sipariş API\",\"status\":\"PARTIAL_OUTAGE\"}")
			.contains("\"stage\":\"Neden Belirlendi\"")
			.contains("\"message\":\"Neden belirlendi, düzeltme uygulanıyor.\"")
			.doesNotContain("GİZLİ İÇ NOT")
			.doesNotContain("Emre")
			.doesNotContain("Kaya")
			.doesNotContain("Yanıt süresi yüksek")
			.doesNotContain("api-1");
	}

	@Test
	@DisplayName("FR-4.9.5 S11 kapanan olay kapanış mesajıyla son 30 günde görünür, 30 günden eski görünmez")
	void recentIncidents() throws Exception {
		Alarms.alertmanager(this.mvc, this.key, "critical", "firing", "fp-1");
		this.actions.acknowledge(1, this.emre);
		this.actions.close(1, this.emre, new IncidentActionService.CloseCommand("Bağlantı havuzu büyütüldü.", null));

		String body = status();
		assertThat(body).contains("\"ongoing\":[]")
			.contains("\"overallText\":\"Tüm servisler çalışıyor\"")
			.contains("\"service\":\"Sipariş API\"")
			.contains("\"message\":\"Sorun giderildi. Servis normal çalışıyor.\"")
			.doesNotContain("Bağlantı havuzu");

		this.clock.advance(Duration.ofDays(31));
		assertThat(status()).contains("\"recent\":[]");
	}

}
