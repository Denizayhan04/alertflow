package com.alertflow.reporting;

import java.util.List;
import java.util.Set;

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
import com.alertflow.support.Alarms;
import com.alertflow.support.Browser;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

/** Olay geçmişi ve nöbet yükü (PRD 7.8). Test saati 21.12.2026 03:00 İstanbul; Emre 14.12 09:00'dan beri nöbetçi. */
@IntegrationTest
class HistoryIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	ServiceAdminService services;

	@Autowired
	PolicyService policies;

	long emre;

	String key;

	@BeforeEach
	void setUp() {
		this.data.reset();
		long admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.data.user("sup@example.com", Role.SUPERVISOR);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.data.rename(this.emre, "Emre", "Kaya");
		long team = this.data.team("Backend", this.emre);
		this.data.rotation(team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand(
				"Sipariş API", null, team, IntegrationType.ALERTMANAGER, true), admin);
		this.key = created.key();
		this.policies.update(created.service().getId(), 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true,
				admin);
	}

	private Browser login(String email) throws Exception {
		Browser b = new Browser(this.mvc);
		assertThat(b.login(email, TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
		return b;
	}

	private void fire(String fingerprint) throws Exception {
		assertThat(Alarms.alertmanager(this.mvc, this.key, "critical", "firing", fingerprint).getResponse().getStatus())
			.isEqualTo(202);
	}

	private long incidentId(long number) {
		return this.data.jdbc().queryForObject("select id from incident where number = ?", Long.class, number);
	}

	@Test
	@DisplayName("FR-4.8.7 olay geçmişine yalnızca Üst Seviye Yetkili ve Sistem Yöneticisi erişir")
	void onlySupervisorAndAdmin() throws Exception {
		assertThat(login("emre@example.com").get("/api/v1/history/incidents").getResponse().getStatus()).isEqualTo(403);
		assertThat(login("sup@example.com").get("/api/v1/history/incidents").getResponse().getStatus()).isEqualTo(200);
		assertThat(login("admin@example.com").get("/api/v1/history/on-call-load").getResponse().getStatus())
			.isEqualTo(200);
	}

	@Test
	@DisplayName("4.8-A2 bitiş başlangıçtan önceyse veya aralık 1 yıldan uzunsa 400 ve alan hatası")
	void rangeValidation() throws Exception {
		Browser sup = login("sup@example.com");

		MvcResult reversed = sup.get("/api/v1/history/incidents?from=2026-12-10&to=2026-12-01");
		assertThat(reversed.getResponse().getStatus()).isEqualTo(400);
		assertThat(reversed.getResponse().getContentAsString()).contains("\"to\"");
		assertThat(sup.get("/api/v1/history/summary?from=2025-01-01&to=2026-12-01").getResponse().getStatus())
			.isEqualTo(400);
	}

	@Test
	@DisplayName("FR-4.8.1-4 son 30 günün olayları listelenir; yükseltilen olay oranı ve ekip ortalamaları hesaplanır")
	void listAndSummary() throws Exception {
		fire("fp-1");
		fire("fp-2");
		this.data.jdbc().update("""
				insert into timeline_entry (incident_id, occurred_at, type, description)
				values (?, now(), 'ESCALATED', 'Kademe 2')""", incidentId(1));
		Browser sup = login("sup@example.com");

		String list = sup.get("/api/v1/history/incidents").getResponse().getContentAsString();
		assertThat(list).contains("\"displayNumber\":\"OLY-2\"", "\"displayNumber\":\"OLY-1\"", "\"total\":2",
				"\"size\":25");
		assertThat(list.indexOf("OLY-2")).isLessThan(list.indexOf("OLY-1"));

		String summary = sup.get("/api/v1/history/summary").getResponse().getContentAsString();
		assertThat(summary).contains("\"total\":2", "\"escalated\":1", "\"escalatedRate\":50.0",
				"\"teamName\":\"Backend\"");

		assertThat(sup.get("/api/v1/history/incidents?severity=WARNING").getResponse().getContentAsString())
			.contains("\"total\":0");
	}

	@Test
	@DisplayName("FR-4.8.5 nöbet yükü: nöbet saati, kanal sayısından bağımsız bildirim sayısı ve 00:00-07:00 bildirimleri")
	void onCallLoad() throws Exception {
		fire("fp-1");
		long incident = incidentId(1);
		// 16.12 02:00 İstanbul: aynı kademe ve deneme iki kanaldan (1 sayılır, gece); 16.12 10:00: başka kademe.
		for (Object[] n : List.of(new Object[] { "EMAIL", 5, "2026-12-15T23:00:00Z" },
				new Object[] { "TELEGRAM", 5, "2026-12-15T23:00:05Z" },
				new Object[] { "EMAIL", 6, "2026-12-16T07:00:00Z" })) {
			this.data.jdbc().update("""
					insert into notification (incident_id, user_id, channel, purpose, level, attempt, status, created_at, sent_at)
					values (?, ?, ?, 'ESCALATION', ?, 0, 'SENT', ?::timestamptz, ?::timestamptz)""", incident, this.emre,
					n[0], n[1], n[2], n[2]);
		}

		String load = login("sup@example.com").get("/api/v1/history/on-call-load?from=2026-12-14&to=2026-12-20")
			.getResponse()
			.getContentAsString();

		// 14.12 09:00 - 21.12 00:00 = 159 saat.
		assertThat(load).contains("\"name\":\"Emre Kaya\"", "\"onCallHours\":159.0", "\"notifications\":2",
				"\"nightNotifications\":1");
		assertThat(load).doesNotContain("mtta", "Mtta");
	}

}
