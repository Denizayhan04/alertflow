package com.alertflow.reporting;

import java.util.List;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.escalation.PolicyService;
import com.alertflow.incident.IncidentActionService;
import com.alertflow.support.Alarms;
import com.alertflow.support.Browser;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

/** Olay raporu (PRD 7.7, S18). Test saati 21.12.2026 03:00 İstanbul. */
@IntegrationTest
class ReportIntegrationTest {

	private static final String REPORT = "/api/v1/incidents/1/report";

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

	long emre;

	long deniz;

	@BeforeEach
	void setUp() throws Exception {
		this.data.reset();
		long admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.deniz = this.data.user("deniz@example.com", Role.ON_CALL_ENGINEER);
		this.data.rename(this.emre, "Emre", "Kaya");
		long team = this.data.team("Backend", this.emre);
		this.data.rotation(team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand(
				"Ödeme Servisi", null, team, IntegrationType.ALERTMANAGER, true), admin);
		this.policies.update(created.service().getId(), 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true,
				admin);
		assertThat(Alarms.alertmanager(this.mvc, created.key(), "critical", "firing", "fp-1").getResponse().getStatus())
			.isEqualTo(202);
	}

	private Browser login(String email) throws Exception {
		Browser b = new Browser(this.mvc);
		assertThat(b.login(email, TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
		return b;
	}

	private void ackAndClose() {
		this.actions.acknowledge(1, this.emre);
		this.actions.close(1, this.emre, new IncidentActionService.CloseCommand("Bağlantı havuzu büyütüldü.", null));
	}

	private String completeReport() {
		return """
				{"summary":"Ödeme servisi 20 dakika yanıt vermedi.",
				 "rootCause":"Veritabanı bağlantı havuzu çok küçüktü; yoğunlukta istekler kuyrukta bekledi.",
				 "impact":"Müşterilerin yaklaşık yüzde otuzu ödeme yapamadı.",
				 "actions":[{"description":"Bağlantı havuzu izlemesi eklensin (ğüşiöçİ)","ownerUserId":%d,"dueDate":"2026-12-28"}]}
				""".formatted(this.emre);
	}

	@Test
	@DisplayName("FR-4.7.1 rapor yalnızca kapatılmış olay için oluşturulabilir")
	void reportOnlyForResolvedIncident() throws Exception {
		this.actions.acknowledge(1, this.emre);
		Browser emre = login("emre@example.com");

		assertThat(emre.postJson(REPORT, "{}").getResponse().getStatus()).isEqualTo(409);
	}

	@Test
	@DisplayName("S18 FR-4.7.2-6 taslak, eksik alanla yayımlama 400, tam yayımlama, düzenleme denemesi 409, Türkçe PDF")
	void draftPublishEditAndPdf() throws Exception {
		ackAndClose();
		Browser emre = login("emre@example.com");

		// Taslak: otomatik alanlar ve zaman çizelgesi dolu (FR-4.7.2, FR-4.7.3).
		MvcResult created = emre.postJson(REPORT, "{}");
		assertThat(created.getResponse().getStatus()).isEqualTo(200);
		String draft = created.getResponse().getContentAsString();
		assertThat(draft).contains("\"status\":\"DRAFT\"", "\"displayNumber\":\"OLY-1\"", "\"mttaMinutes\":0",
				"\"timeline\":[{", "\"canEdit\":true");

		// Eksik alanlarla kaydetmek serbest (4.7-A1).
		assertThat(emre.put(REPORT, "{\"summary\":\"Kısa özet\"}").getResponse().getStatus()).isEqualTo(200);

		// Eksik alanla yayımlama: 400 ve alan listesi; taslak korunur.
		MvcResult incomplete = emre.postJson(REPORT + "/publish",
				"{\"summary\":\"Kısa özet\",\"rootCause\":\"çok kısa\",\"actions\":[{\"description\":\"Önlem\","
						+ "\"dueDate\":\"2026-12-20\"}]}");
		assertThat(incomplete.getResponse().getStatus()).isEqualTo(400);
		assertThat(incomplete.getResponse().getContentAsString()).contains("\"rootCause\"", "\"impact\"",
				"\"actions[0].ownerUserId\"", "\"actions[0].dueDate\"");
		assertThat(this.data.count("select count(*) from incident_report where status = 'DRAFT' and summary = 'Kısa özet'"))
			.isEqualTo(1);

		// Tam yayımlama.
		MvcResult published = emre.postJson(REPORT + "/publish", completeReport());
		assertThat(published.getResponse().getStatus()).isEqualTo(200);
		assertThat(published.getResponse().getContentAsString()).contains("\"status\":\"PUBLISHED\"",
				"\"publishedBy\":\"Emre Kaya\"", "\"canEdit\":false");
		assertThat(this.data.count("select count(*) from audit_log where action = 'REPORT_PUBLISHED'")).isEqualTo(1);

		// Yayımlanmış rapor düzenlenemez (FR-4.7.5).
		assertThat(emre.put(REPORT, completeReport()).getResponse().getStatus()).isEqualTo(409);
		assertThat(emre.postJson(REPORT + "/publish", completeReport()).getResponse().getStatus()).isEqualTo(409);

		// Diğer panel kullanıcısı yayımlanmış raporu görür ve PDF indirir (FR-4.7.6).
		Browser deniz = login("deniz@example.com");
		assertThat(deniz.get(REPORT).getResponse().getStatus()).isEqualTo(200);
		MvcResult pdf = deniz.get(REPORT + "/pdf");
		assertThat(pdf.getResponse().getStatus()).isEqualTo(200);
		assertThat(pdf.getResponse().getHeader("Content-Disposition")).contains("OLY-1-olay-raporu.pdf");
		try (PDDocument doc = Loader.loadPDF(pdf.getResponse().getContentAsByteArray())) {
			String text = new PDFTextStripper().getText(doc);
			assertThat(text).contains("OLY-1 Olay Raporu", "Ödeme Servisi", "Kök neden", "Önlemler", "Emre Kaya",
					"ğüşiöçİ", "Bağlantı havuzu izlemesi");
		}
	}

	@Test
	@DisplayName("BR-1 raporu yalnızca olayı üstlenen kişi veya Üst Seviye Yetkili oluşturur; taslağı başkası göremez")
	void onlyOwnerCreatesReport() throws Exception {
		ackAndClose();
		Browser deniz = login("deniz@example.com");

		assertThat(deniz.postJson(REPORT, "{}").getResponse().getStatus()).isEqualTo(403);
		login("emre@example.com").postJson(REPORT, "{}");
		assertThat(deniz.get(REPORT).getResponse().getStatus()).isEqualTo(404);
	}

}
