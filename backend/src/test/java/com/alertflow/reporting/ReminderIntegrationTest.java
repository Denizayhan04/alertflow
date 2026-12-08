package com.alertflow.reporting;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.escalation.PolicyService;
import com.alertflow.incident.IncidentActionService;
import com.alertflow.oncall.ShiftReminderJob;
import com.alertflow.support.Alarms;
import com.alertflow.support.Browser;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.FakeTelegram;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

/** Rapor (FR-4.7.7) ve nöbet (FR-4.11.8) hatırlatmaları. */
@IntegrationTest
class ReminderIntegrationTest {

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
	ReportReminderJob.Reminders reportReminders;

	@Autowired
	ShiftReminderJob.Reminders shiftReminders;

	@Autowired
	CapturingMailSender mail;

	@Autowired
	FakeTelegram telegram;

	@Autowired
	MutableClock clock;

	long emre;

	long deniz;

	long team;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.deniz = this.data.user("deniz@example.com", Role.ON_CALL_ENGINEER);
		this.team = this.data.team("Backend", this.emre, this.deniz);
	}

	private void resolvedIncident() throws Exception {
		long admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.data.rotation(this.team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand(
				"Ödeme Servisi", null, this.team, IntegrationType.ALERTMANAGER, true), admin);
		this.policies.update(created.service().getId(), 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true,
				admin);
		Alarms.alertmanager(this.mvc, created.key(), "critical", "firing", "fp-1");
		this.actions.acknowledge(1, this.emre);
		this.actions.close(1, this.emre, new IncidentActionService.CloseCommand("Düzeltildi.", null));
		this.mail.clear();
	}

	@Test
	@DisplayName("FR-4.7.7 kapanıştan 72 saat sonra yayımlanmamış rapor için üstlenene bir kez hatırlatma gider")
	void reportReminderOnce() throws Exception {
		resolvedIncident();

		this.clock.advance(Duration.ofHours(71));
		this.reportReminders.run();
		assertThat(this.mail.to("emre@example.com")).isEmpty();

		this.clock.advance(Duration.ofHours(2));
		this.reportReminders.run();
		this.reportReminders.run();
		assertThat(this.mail.to("emre@example.com")).singleElement()
			.satisfies(m -> assertThat(m.subject()).isEqualTo("[AlertFlow] OLY-1 olay raporu bekliyor"))
			.satisfies(m -> assertThat(m.text()).contains("/olaylar/1/rapor"));
	}

	@Test
	@DisplayName("FR-4.7.7 yayımlanmış rapor için hatırlatma gitmez")
	void noReminderForPublishedReport() throws Exception {
		resolvedIncident();
		Browser emre = new Browser(this.mvc);
		emre.login("emre@example.com", TestData.PASSWORD);
		emre.postJson("/api/v1/incidents/1/report", "{}");
		assertThat(emre.postJson("/api/v1/incidents/1/report/publish", """
				{"summary":"Ödeme servisi yanıt vermedi.",
				 "rootCause":"Veritabanı bağlantı havuzu yoğunlukta yetersiz kaldı.",
				 "impact":"Ödemelerin bir kısmı başarısız oldu.",
				 "actions":[{"description":"Havuz izlemesi","ownerUserId":%d,"dueDate":"2026-12-28"}]}
				""".formatted(this.emre)).getResponse().getStatus()).isEqualTo(200);
		this.mail.clear();

		this.clock.advance(Duration.ofHours(73));
		this.reportReminders.run();
		assertThat(this.mail.to("emre@example.com")).isEmpty();
	}

	@Test
	@DisplayName("FR-4.11.8 nöbet başlamadan 24 saat önce nöbetçiye e-posta ve Telegram hatırlatması bir kez gider")
	void shiftReminderOnce() {
		// Emre 14.12, Deniz 21.12, Emre 28.12 Pazartesi 09:00 İstanbul (06:00Z) nöbeti devralır.
		this.data.rotation(this.team, "2026-12-14", this.emre, this.deniz);
		this.data.linkTelegram(this.emre, 77L);
		Instant handover = Instant.parse("2026-12-28T06:00:00Z");

		this.clock.set(handover.minus(Duration.ofMinutes(23 * 60 + 30)).minus(Duration.ofHours(1)));
		this.shiftReminders.run();
		assertThat(this.mail.to("emre@example.com")).isEmpty();

		this.clock.set(handover.minus(Duration.ofMinutes(23 * 60 + 30)));
		this.shiftReminders.run();
		assertThat(this.mail.to("emre@example.com")).singleElement()
			.satisfies(m -> assertThat(m.subject()).isEqualTo("[AlertFlow] Nöbet hatırlatması: Backend"))
			.satisfies(m -> assertThat(m.text()).contains("28.12.2026 09:00"));
		assertThat(this.telegram.to(77L)).singleElement()
			.satisfies(t -> assertThat(t.text()).contains("Backend", "28.12.2026 09:00"));
		assertThat(this.mail.to("deniz@example.com")).isEmpty();

		this.clock.advance(Duration.ofHours(1));
		this.shiftReminders.run();
		assertThat(this.mail.to("emre@example.com")).hasSize(1);
	}

}
