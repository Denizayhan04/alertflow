package com.alertflow.escalation;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.support.Alarms;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Yükseltme durum makinesi (PRD 6.5) gerçek Quartz JDBC deposuyla. Test profilinde 1 "dk" = 1 sn. Saat 21.12.2026
 * 03:00 İstanbul; rotasyon 14.12.2026'da başladığı için Backend nöbetçisi Emre'dir.
 */
@IntegrationTest
class EscalationIntegrationTest {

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
	EscalationService escalation;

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
		this.supervisor = this.data.user("sup@example.com", Role.SUPERVISOR);
		this.team = this.data.team("Backend", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand("Sipariş API",
				null, this.team, IntegrationType.ALERTMANAGER, true), this.admin);
		this.service = created.service().getId();
		this.key = created.key();
	}

	private void policy(int level1Wait, int level2Wait, int repeat, long... level2Targets) {
		Set<Long> targets = new java.util.LinkedHashSet<>();
		for (long t : level2Targets) {
			targets.add(t);
		}
		this.policies.update(this.service, repeat, List.of(new PolicyService.LevelCommand(level1Wait, Set.of()),
				new PolicyService.LevelCommand(level2Wait, targets)), false, this.admin);
	}

	private void fire(String fingerprint) throws Exception {
		assertThat(Alarms.alertmanager(this.mvc, this.key, "critical", "firing", fingerprint).getResponse().getStatus())
			.isEqualTo(202);
	}

	private List<CapturingMailSender.Mail> to(String email) {
		return this.mail.to(email);
	}

	private List<String> timeline(long incidentId) {
		return this.data.jdbc()
			.queryForList("select description from timeline_entry where incident_id = ? order by id", String.class, incidentId);
	}

	@Test
	@DisplayName("S3 FR-4.3.3 FR-4.3.4 PERF-2 kimse üstlenmezse bekleme sonunda Kademe 2 bildirilir, sapma ≤ 30 sn, ESCALATED kaydı")
	void s3EscalatesToLevelTwo() throws Exception {
		this.data.rotation(this.team, "2026-12-14", this.emre);
		policy(2, 5, 0, this.supervisor);
		fire("fp-1");

		await().atMost(Duration.ofSeconds(10)).until(() -> to("emre@example.com").size() == 1);
		await().atMost(Duration.ofSeconds(35)).until(() -> to("sup@example.com").size() == 1);
		long deviationMillis = to("sup@example.com").get(0).atMillis() - to("emre@example.com").get(0).atMillis() - 2000;
		assertThat(deviationMillis).isBetween(-500L, 30_000L);
		assertThat(timeline(1)).contains("Yükseltildi: Kademe 2");
		assertThat(this.data.count("select current_level from incident where id = 1")).isEqualTo(2);
	}

	@Test
	@DisplayName("S4 FR-4.3.7 son kademe 2 kez yeniden bildirilir, sonra Yanıtsız ve yöneticilere e-posta; olay hâlâ TRIGGERED")
	void s4RepeatsThenMarksUnanswered() throws Exception {
		this.data.rotation(this.team, "2026-12-14", this.emre);
		policy(1, 1, 2, this.supervisor);
		fire("fp-1");

		await().atMost(Duration.ofSeconds(30)).until(() -> !to("admin@example.com").isEmpty());
		assertThat(to("emre@example.com")).hasSize(1);
		assertThat(to("sup@example.com")).hasSize(3);
		assertThat(this.data.jdbc().queryForList("select attempt from notification where user_id = ? order by attempt",
				Integer.class, this.supervisor)).containsExactly(0, 1, 2);
		assertThat(to("admin@example.com").get(0).subject()).isEqualTo("[AlertFlow] Yanıtsız olay: OLY-1");
		assertThat(this.data.count("select count(*) from incident where unanswered and status = 'TRIGGERED'")).isEqualTo(1);
		assertThat(timeline(1)).contains("Yanıtsız olarak işaretlendi");
	}

	@Test
	@DisplayName("S5 FR-4.3.10 QA-5 SEC-16 Kademe 1 beklerken zamanlayıcı durup aynı veritabanıyla başlarsa Kademe 2 ≤ 30 sn içinde, bir kez gider")
	void s5SurvivesSchedulerRestart() throws Exception {
		this.data.rotation(this.team, "2026-12-14", this.emre);
		policy(1, 1, 0, this.supervisor);
		fire("fp-1");
		await().atMost(Duration.ofSeconds(10)).until(() -> to("emre@example.com").size() == 1);

		this.scheduler.standby();
		try {
			// Kademe 2'nin zamanı (1 sn) ve misfire eşiği (10 sn) geçer: iş "kaçırılmış" olur.
			Thread.sleep(12_000);
			assertThat(to("sup@example.com")).isEmpty();
		}
		finally {
			this.scheduler.start();
		}
		long restartedAt = System.currentTimeMillis();
		await().atMost(Duration.ofSeconds(30)).until(() -> to("sup@example.com").size() == 1);
		assertThat(to("sup@example.com").get(0).atMillis() - restartedAt).isLessThan(30_000);

		Thread.sleep(2500);
		assertThat(to("sup@example.com")).hasSize(1);
		assertThat(to("emre@example.com")).hasSize(1);
	}

	@Test
	@DisplayName("S15 FR-4.3.6 takvimde boşluk varken Kademe 1 atlanır, Kademe 2 bildirilir, yöneticilere boşluk e-postası")
	void s15GapSkipsLevelOne() throws Exception {
		policy(5, 1, 0, this.supervisor);
		fire("fp-1");

		await().atMost(Duration.ofSeconds(10)).until(() -> to("sup@example.com").size() == 1);
		await().atMost(Duration.ofSeconds(5)).until(() -> !to("admin@example.com").isEmpty());
		assertThat(to("admin@example.com").get(0).subject()).isEqualTo("[AlertFlow] Nöbet takviminde boşluk: OLY-1");
		assertThat(to("admin@example.com").get(0).text()).contains("Backend ekibinde şu an nöbetçi yok, Kademe 1 atlandı.");
		assertThat(timeline(1)).contains("Kademe 1 atlandı: ekipte şu an nöbetçi yok", "Yükseltildi: Kademe 2");
		assertThat(to("emre@example.com")).isEmpty();
	}

	@Test
	@DisplayName("S16 FR-4.11.3 FR-4.11.4 takas aralığında açılan olayda takastaki kişi bildirilir")
	void s16SwapReplacementIsNotified() throws Exception {
		long can = this.data.user("can@example.com", Role.ON_CALL_ENGINEER);
		this.data.jdbc().update("insert into team_member (team_id, user_id) values (?, ?)", this.team, can);
		this.data.rotation(this.team, "2026-12-14", this.emre);
		this.data.swap(this.team, "2026-12-20T00:00:00Z", "2026-12-22T00:00:00Z", can);
		policy(5, 5, 0, this.supervisor);
		fire("fp-1");

		await().atMost(Duration.ofSeconds(10)).until(() -> to("can@example.com").size() == 1);
		assertThat(to("emre@example.com")).isEmpty();
	}

	@Test
	@DisplayName("S17 FR-4.3.11 FR-4.12.7 kural değişince açık olay eski kopyaya, yeni olay yeni kurala göre yükseltilir")
	void s17SnapshotIsUsed() throws Exception {
		long other = this.data.user("sup2@example.com", Role.SUPERVISOR);
		this.data.rotation(this.team, "2026-12-14", this.emre);
		policy(2, 5, 0, this.supervisor);
		fire("fp-old");
		policy(2, 5, 0, other);
		fire("fp-new");

		await().atMost(Duration.ofSeconds(15))
			.until(() -> to("sup@example.com").size() == 1 && to("sup2@example.com").size() == 1);
		assertThat(this.data.count("select count(*) from notification where incident_id = 1 and user_id = ?", this.supervisor))
			.isEqualTo(1);
		assertThat(this.data.count("select count(*) from notification where incident_id = 2 and user_id = ?", other))
			.isEqualTo(1);
		assertThat(this.data.count("select count(*) from notification where incident_id = 1 and user_id = ?", other)).isZero();
	}

	@Test
	@DisplayName("FR-4.3.5 SEC-17 aynı kademe ve deneme işi iki kez çalışsa da kişiye tek bildirim gider")
	void sameJobTwiceSendsOnce() throws Exception {
		this.data.rotation(this.team, "2026-12-14", this.emre);
		policy(30, 30, 0, this.supervisor);
		fire("fp-1");
		await().atMost(Duration.ofSeconds(10)).until(() -> to("emre@example.com").size() == 1);

		this.escalation.runLevel(1, 1, 0);
		Thread.sleep(500);
		assertThat(to("emre@example.com")).hasSize(1);
		assertThat(this.data.count("select count(*) from notification where incident_id = 1")).isEqualTo(1);
	}

	@Test
	@DisplayName("PRD 6.6 D12 SMTP hatasında 1 kez yeniden denenir; ikinci hata FAILED ve zaman çizelgesine yazılır")
	void smtpRetry() throws Exception {
		this.data.rotation(this.team, "2026-12-14", this.emre);
		policy(30, 30, 0, this.supervisor);

		this.mail.failNext(1);
		fire("fp-ok");
		await().atMost(Duration.ofSeconds(10)).until(() -> to("emre@example.com").size() == 1);
		await().atMost(Duration.ofSeconds(5))
			.until(() -> this.data.count("select count(*) from notification where incident_id = 1 and status = 'SENT'") == 1);

		this.mail.failNext(2);
		fire("fp-fail");
		await().atMost(Duration.ofSeconds(10))
			.until(() -> this.data.count("select count(*) from notification where incident_id = 2 and status = 'FAILED'") == 1);
		assertThat(timeline(2)).contains("Bildirim başarısız: A. Yılmaz (e-posta)", "Kişiye ulaşılamadı: A. Yılmaz");
		assertThat(to("emre@example.com")).hasSize(1);
	}

}
