package com.alertflow.webhook;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.quartz.impl.matchers.GroupMatcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.escalation.PolicyService;
import com.alertflow.support.Alarms;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Backend ekibinin nöbetçisi Emre Kaya; Sipariş API'nin kuralı Kademe 1 (1 "dk") ve Kademe 2 (Üst Seviye Yetkili).
 * Test profilinde 1 "dk" = 1 sn.
 */
@IntegrationTest
class WebhookIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	CapturingMailSender mail;

	@Autowired
	ServiceAdminService services;

	@Autowired
	PolicyService policies;

	@Autowired
	Scheduler scheduler;

	long admin;

	long emre;

	long supervisor;

	long team;

	long service;

	String key;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.data.rename(this.emre, "Emre", "Kaya");
		this.supervisor = this.data.user("sup@example.com", Role.SUPERVISOR);
		this.team = this.data.team("Backend", this.emre);
		this.data.rotation(this.team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand("Sipariş API",
				null, this.team, IntegrationType.ALERTMANAGER, true), this.admin);
		this.service = created.service().getId();
		this.key = created.key();
		this.policies.update(this.service, 0, List.of(new PolicyService.LevelCommand(1, Set.of()),
				new PolicyService.LevelCommand(1, Set.of(this.supervisor))), false, this.admin);
	}

	private MvcResult fire(String severity, String status, String fingerprint) throws Exception {
		return Alarms.alertmanager(this.mvc, this.key, severity, status, fingerprint);
	}

	private static String body(MvcResult r) throws Exception {
		return r.getResponse().getContentAsString();
	}

	private List<String> timeline() {
		return this.data.jdbc().queryForList("select description from timeline_entry order by id", String.class);
	}

	private String serviceStatus() {
		return this.data.jdbc().queryForObject("select status from monitored_service where id = ?", String.class, this.service);
	}

	@Test
	@DisplayName("S1 FR-4.2.1-9 FR-4.3.1 FR-4.3.2 FR-4.3.9 BR-9 critical alarm OLY-1 açar, servis Büyük Kesinti, nöbetçiye 10 sn içinde e-posta")
	void s1CriticalAlarmOpensIncidentAndNotifiesOnCall() throws Exception {
		MvcResult r = fire("critical", "firing", "c4f1e2a9b7d3");
		assertThat(r.getResponse().getStatus()).as(body(r)).isEqualTo(202);
		assertThat(body(r)).isEqualTo("{\"receivedAlerts\":1}");

		assertThat(this.data.count("select count(*) from incident where number = 1 and status = 'TRIGGERED' and severity = 'CRITICAL' and impact = 'MAJOR_OUTAGE' and title = 'Yanıt süresi yüksek'"))
			.isEqualTo(1);
		assertThat(serviceStatus()).isEqualTo("MAJOR_OUTAGE");
		assertThat(this.data.count("select count(*) from alert where raw_body ->> 'receiver' = 'alertflow' and raw_body ->> 'fingerprint' = 'c4f1e2a9b7d3'"))
			.isEqualTo(1);

		await().atMost(Duration.ofSeconds(10)).until(() -> !this.mail.to("emre@example.com").isEmpty());
		CapturingMailSender.Mail m = this.mail.to("emre@example.com").get(0);
		assertThat(m.subject()).isEqualTo("[AlertFlow][KRİTİK] Sipariş API: Yanıt süresi yüksek");
		assertThat(m.text()).contains("OLY-1").contains("Kademe: 1").matches("(?s).*/ustlen\\?t=[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}\\s.*");
		assertThat(m.text()).doesNotContain("api-1:8080");
		assertThat(this.data.count("select count(*) from ack_token where incident_id = 1 and user_id = ?", this.emre)).isEqualTo(1);
		await().atMost(Duration.ofSeconds(5))
			.untilAsserted(() -> assertThat(timeline()).containsExactly("Alarm alındı (Alertmanager)",
					"Bildirim gönderildi: E. Kaya (e-posta)"));
		assertThat(this.data.count("select count(*) from notification where status = 'SENT' and channel = 'EMAIL' and level = 1"))
			.isEqualTo(1);
	}

	@Test
	@DisplayName("S2 FR-4.2.5 FR-4.2.7 aynı fingerprint ile ikinci alarm yeni olay açmaz, alert_count 2 olur, bildirim gitmez")
	void s2RepeatedAlarmIsDeduplicated() throws Exception {
		fire("critical", "firing", "fp-1");
		await().atMost(Duration.ofSeconds(10)).until(() -> this.mail.to("emre@example.com").size() == 1);
		assertThat(fire("critical", "firing", "fp-1").getResponse().getStatus()).isEqualTo(202);

		assertThat(this.data.count("select count(*) from incident")).isEqualTo(1);
		assertThat(this.data.count("select alert_count from incident")).isEqualTo(2);
		assertThat(this.data.count("select count(*) from alert where incident_id = 1")).isEqualTo(2);
		assertThat(timeline()).contains("Tekrar alarm alındı (toplam 2)");
		assertThat(this.mail.to("emre@example.com")).hasSize(1);
	}

	@Test
	@DisplayName("S12 FR-4.2.10 üstlenilmemiş olayda resolved alarm: zaman çizelgesi, yükseltme durur, olay açık kalır")
	void s12ResolvedAlarmStopsEscalation() throws Exception {
		// Yavaş CI makinesinde de resolved alarmı Kademe 2'den önce gelsin: Kademe 1 beklemesi 4 sn.
		this.policies.update(this.service, 0, List.of(new PolicyService.LevelCommand(4, Set.of()),
				new PolicyService.LevelCommand(1, Set.of(this.supervisor))), false, this.admin);
		fire("critical", "firing", "fp-1");
		await().atMost(Duration.ofSeconds(10)).until(() -> this.mail.to("emre@example.com").size() == 1);
		assertThat(fire("critical", "resolved", "fp-1").getResponse().getStatus()).isEqualTo(202);

		assertThat(this.data.count("select count(*) from incident where status = 'TRIGGERED' and escalation_stopped and source_resolved_at is not null"))
			.isEqualTo(1);
		assertThat(timeline()).contains("Kaynak alarm çözüldü");
		assertThat(this.scheduler.getJobKeys(GroupMatcher.jobGroupEquals("incident-1"))).isEmpty();
		// Kademe 1 beklemesi (4 sn) geçse de Kademe 2 bildirilmez.
		Thread.sleep(5000);
		assertThat(this.mail.to("sup@example.com")).isEmpty();
	}

	@Test
	@DisplayName("S13 FR-4.2.11 BR-9 info alarm olay açar; bildirim, yükseltme yok, servis durumu değişmez")
	void s13InfoAlarm() throws Exception {
		assertThat(fire("info", "firing", "fp-info").getResponse().getStatus()).isEqualTo(202);
		assertThat(this.data.count("select count(*) from incident where severity = 'INFO' and impact is null and policy_snapshot is null"))
			.isEqualTo(1);
		assertThat(serviceStatus()).isEqualTo("OPERATIONAL");
		assertThat(this.scheduler.getJobKeys(GroupMatcher.jobGroupEquals("incident-1"))).isEmpty();
		Thread.sleep(1500);
		assertThat(this.mail.sent()).isEmpty();
	}

	@Test
	@DisplayName("S14 FR-4.2.12 FR-4.13.7 FR-4.2.13 IF-16 geçersiz anahtar 401 + güvenlik günlüğü, pasif servis 401, bozuk gövde 400 + alanlar, 61. istek 429")
	void s14Rejections() throws Exception {
		MvcResult wrong = Alarms.alertmanager(this.mvc, "af_yanlis", "critical", "firing", "x");
		assertThat(wrong.getResponse().getStatus()).isEqualTo(401);
		assertThat(this.data.count("select count(*) from audit_log where action = 'WEBHOOK_AUTH_FAILED' and ip = '198.18.0.7'"))
			.isEqualTo(1);

		MvcResult bad = Alarms.send(this.mvc, "/api/v1/webhooks/alertmanager", this.key,
				"{\"alerts\":[{\"status\":\"firing\",\"labels\":{}}]}");
		assertThat(bad.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(bad)).contains("alerts[0].fingerprint").contains("alerts[0].labels.alertname");
		MvcResult badGeneric = Alarms.send(this.mvc, "/api/v1/webhooks/generic", this.key,
				"{\"title\":\"x\",\"severity\":\"fatal\",\"status\":\"firing\"}");
		assertThat(body(badGeneric)).contains("dedupKey").contains("critical, warning veya info olmalıdır.");
		MvcResult notJson = Alarms.send(this.mvc, "/api/v1/webhooks/generic", this.key, "{bozuk");
		assertThat(notJson.getResponse().getStatus()).isEqualTo(400);

		// Önceki 3 istek de sayıldı; toplam 60'a tamamla, 61. reddedilir.
		for (int i = 0; i < 57; i++) {
			assertThat(Alarms.send(this.mvc, "/api/v1/webhooks/generic", this.key,
					"{\"dedupKey\":\"rl\",\"title\":\"Sınır\",\"severity\":\"info\",\"status\":\"firing\"}")
				.getResponse()
				.getStatus()).isEqualTo(202);
		}
		assertThat(Alarms.send(this.mvc, "/api/v1/webhooks/generic", this.key,
				"{\"dedupKey\":\"rl\",\"title\":\"Sınır\",\"severity\":\"info\",\"status\":\"firing\"}")
			.getResponse()
			.getStatus()).isEqualTo(429);

		this.services.setActive(this.service, false, this.admin);
		assertThat(fire("critical", "firing", "y").getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	@DisplayName("FR-4.2.2 FR-4.2.5 genel biçim dedupKey ile tekilleşir; Alertmanager isteğindeki her alarm ayrı işlenir")
	void genericFormatAndMultipleAlerts() throws Exception {
		String generic = "{\"dedupKey\":\"disk-db1\",\"title\":\"Disk doluluk %90\",\"severity\":\"warning\",\"status\":\"firing\",\"description\":\"db1 /var %90\"}";
		assertThat(Alarms.send(this.mvc, "/api/v1/webhooks/generic", this.key, generic).getResponse().getStatus()).isEqualTo(202);
		Alarms.send(this.mvc, "/api/v1/webhooks/generic", this.key, generic);
		assertThat(this.data.count("select count(*) from incident where fingerprint = 'disk-db1' and alert_count = 2 and impact = 'DEGRADED_PERFORMANCE' and source = 'GENERIC'"))
			.isEqualTo(1);
		assertThat(serviceStatus()).isEqualTo("DEGRADED_PERFORMANCE");

		String two = """
				{"version":"4","status":"firing","alerts":[
				 {"labels":{"alertname":"A","severity":"critical"},"fingerprint":"a1"},
				 {"labels":{"alertname":"B","severity":"bilinmeyen"},"fingerprint":"b1"}]}""";
		MvcResult r = Alarms.send(this.mvc, "/api/v1/webhooks/alertmanager", this.key, two);
		assertThat(((Number) JsonPath.read(body(r), "$.receivedAlerts")).intValue()).isEqualTo(2);
		assertThat(this.data.count("select count(*) from incident where fingerprint = 'a1' and title = 'A' and severity = 'CRITICAL'"))
			.isEqualTo(1);
		assertThat(this.data.count("select count(*) from incident where fingerprint = 'b1' and severity = 'WARNING'")).isEqualTo(1);
		assertThat(serviceStatus()).isEqualTo("MAJOR_OUTAGE");
		assertThat(this.data.jdbc().queryForList("select number from incident order by number", Long.class))
			.containsExactly(1L, 2L, 3L);
	}

}
