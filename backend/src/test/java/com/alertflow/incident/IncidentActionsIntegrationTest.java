package com.alertflow.incident;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import com.alertflow.common.error.ApiException;
import com.alertflow.common.error.ErrorCode;
import com.alertflow.escalation.PolicyService;
import com.alertflow.support.Alarms;
import com.alertflow.support.Browser;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Olayı Üstlen, Durumu Güncelle, Kapat (PRD 7.4-7.6; S7-S11). Saat 21.12.2026 03:00 İstanbul; Backend nöbetçisi Emre
 * Kaya. Kademe 1 beklemesi 30 "dk" (30 sn) olduğundan test sırasında yükseltme olmaz.
 */
@IntegrationTest
class IncidentActionsIntegrationTest {

	private static final Pattern ACK_LINK = Pattern.compile("ustlen\\?t=([A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22})");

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
	IncidentActionService actions;

	@Autowired
	MutableClock clock;

	long admin;

	long emre;

	long supervisor;

	long deniz;

	long team;

	long service;

	String key;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.supervisor = this.data.user("sup@example.com", Role.SUPERVISOR);
		this.deniz = this.data.user("deniz@example.com", Role.ON_CALL_ENGINEER);
		this.data.rename(this.emre, "Emre", "Kaya");
		this.data.rename(this.supervisor, "Selin", "Demir");
		this.data.rename(this.deniz, "Deniz", "Arslan");
		this.team = this.data.team("Backend", this.emre);
		this.data.team("Frontend", this.deniz);
		this.data.rotation(this.team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand("Sipariş API",
				null, this.team, IntegrationType.ALERTMANAGER, true), this.admin);
		this.service = created.service().getId();
		this.key = created.key();
		this.policies.update(this.service, 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true, this.admin);
	}

	private void fire(String fingerprint) throws Exception {
		assertThat(Alarms.alertmanager(this.mvc, this.key, "critical", "firing", fingerprint).getResponse().getStatus())
			.isEqualTo(202);
	}

	private Browser login(String email) throws Exception {
		Browser b = new Browser(this.mvc);
		assertThat(b.login(email, TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
		return b;
	}

	private static String body(MvcResult r) throws Exception {
		return r.getResponse().getContentAsString();
	}

	private String status(long number) {
		return this.data.jdbc().queryForObject("select status from incident where number = ?", String.class, number);
	}

	private String serviceStatus() {
		return this.data.jdbc()
			.queryForObject("select status from monitored_service where id = ?", String.class, this.service);
	}

	private List<String> timeline(long number) {
		return this.data.jdbc()
			.queryForList("select t.description from timeline_entry t join incident i on i.id = t.incident_id "
					+ "where i.number = ? order by t.id", String.class, number);
	}

	/** Emre'ye giden son olay e-postasındaki üstlenme anahtarı. */
	private String emailToken() {
		await().atMost(Duration.ofSeconds(10)).until(() -> !this.mail.to("emre@example.com").isEmpty());
		List<CapturingMailSender.Mail> mails = this.mail.to("emre@example.com");
		Matcher m = ACK_LINK.matcher(mails.get(mails.size() - 1).text());
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	private MvcResult publicAck(String method, String token) throws Exception {
		return this.mvc.perform(method.equals("GET") ? MockMvcRequestBuilders.get("/api/v1/public/ack/" + token)
				: MockMvcRequestBuilders.post("/api/v1/public/ack/" + token)).andReturn();
	}

	@Test
	@DisplayName("S7 FR-4.4.5 iki kullanıcı aynı anda üstlenirse biri başarılı, diğeri 409 ve kimin üstlendiği")
	void s7ConcurrentAcknowledge() throws Exception {
		fire("fp-1");
		emailToken();
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		List<Future<ErrorCode>> results = new ArrayList<>();
		for (long user : new long[] { this.emre, this.supervisor }) {
			results.add(pool.submit(() -> {
				start.await();
				try {
					this.actions.acknowledge(1, user);
					return null;
				}
				catch (ApiException ex) {
					return ex.code();
				}
			}));
		}
		start.countDown();
		List<ErrorCode> outcomes = Collections.synchronizedList(new ArrayList<>());
		for (Future<ErrorCode> f : results) {
			outcomes.add(f.get());
		}
		pool.shutdown();
		assertThat(outcomes).containsExactlyInAnyOrder(null, ErrorCode.DURUM_CATISMASI);
		assertThat(status(1)).isEqualTo("ACKNOWLEDGED");
		assertThat(this.data.count("select count(*) from timeline_entry where type = 'ACKNOWLEDGED'")).isEqualTo(1);

		Long acker = this.data.jdbc().queryForObject("select acknowledged_by from incident where number = 1", Long.class);
		String expected = acker == this.emre ? "OLY-1, Emre K. tarafından üstlenildi (03:00)."
				: "OLY-1, Selin D. tarafından üstlenildi (03:00).";
		MvcResult again = login("sup@example.com").postJson("/api/v1/incidents/1/acknowledge", "{}");
		assertThat(again.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(again)).contains(expected);
	}

	@Test
	@DisplayName("S8 4.4-A1 FR-4.4.3 e-posta bağlantısını açmak (GET) durumu değiştirmez; POST üstlenir; tekrar ve süresi dolmuş anahtar 410")
	void s8EmailLink() throws Exception {
		fire("fp-1");
		String token = emailToken();

		MvcResult peek = publicAck("GET", token);
		assertThat(peek.getResponse().getStatus()).isEqualTo(200);
		assertThat(body(peek)).contains("OLY-1").contains("Sipariş API");
		assertThat(status(1)).isEqualTo("TRIGGERED");

		MvcResult ack = publicAck("POST", token);
		assertThat(ack.getResponse().getStatus()).as(body(ack)).isEqualTo(200);
		assertThat(status(1)).isEqualTo("ACKNOWLEDGED");
		assertThat(timeline(1)).contains("Üstlendi: Emre Kaya (e-posta)");
		assertThat(publicAck("POST", token).getResponse().getStatus()).isEqualTo(410);

		fire("fp-2");
		await().atMost(Duration.ofSeconds(10)).until(() -> this.mail.to("emre@example.com").size() == 2);
		String expired = emailToken();
		this.clock.advance(Duration.ofMinutes(61));
		MvcResult late = publicAck("POST", expired);
		assertThat(late.getResponse().getStatus()).isEqualTo(410);
		assertThat(body(late)).contains("Bağlantının süresi doldu. Olayı panelden üstlenebilirsiniz.");
		assertThat(status(2)).isEqualTo("TRIGGERED");
		assertThat(publicAck("GET", "bozuk").getResponse().getStatus()).isEqualTo(404);
	}

	@Test
	@DisplayName("S9 FR-4.4.8 BR-2 FR-4.1.6 başka ekibin nöbetçisi ve yalnızca SA rolü olan kullanıcı üstlenemez: 403 ve denetim izi")
	void s9UnauthorizedAcknowledge() throws Exception {
		fire("fp-1");
		emailToken();
		Browser deniz = login("deniz@example.com");
		assertThat(body(deniz.get("/api/v1/incidents/1"))).contains("\"acknowledge\":false");
		assertThat(deniz.postJson("/api/v1/incidents/1/acknowledge", "{}").getResponse().getStatus()).isEqualTo(403);
		assertThat(login("admin@example.com").postJson("/api/v1/incidents/1/acknowledge", "{}").getResponse().getStatus())
			.isEqualTo(403);
		assertThat(status(1)).isEqualTo("TRIGGERED");
		assertThat(this.data.count("select count(*) from audit_log where action = 'ACCESS_DENIED' and user_id in (?, ?)",
				this.deniz, this.admin)).isEqualTo(2);

		Browser emre = login("emre@example.com");
		assertThat(body(emre.get("/api/v1/incidents"))).contains("\"canAcknowledge\":true");
		MvcResult ok = emre.postJson("/api/v1/incidents/1/acknowledge", "{}");
		assertThat(ok.getResponse().getStatus()).as(body(ok)).isEqualTo(200);
		assertThat(timeline(1)).contains("Üstlendi: Emre Kaya (panel)");
	}

	@Test
	@DisplayName("S10 FR-4.5.1-7 güncelleme: aşama Neden Belirlendi, etki Kısmi Kesinti, kamuya açık mesaj; kişisel veri uyarısı; yalnızca üstlenen veya SUP")
	void s10Update() throws Exception {
		fire("fp-1");
		emailToken();
		Browser emre = login("emre@example.com");
		String update = """
				{"stage":"IDENTIFIED","impact":"PARTIAL_OUTAGE","internalNote":"Veritabanı bağlantı havuzu doldu.",
				 "publicMessage":"Sorunun nedeni belirlendi, düzeltme uygulanıyor."}""";
		assertThat(emre.postJson("/api/v1/incidents/1/updates", update).getResponse().getStatus()).isEqualTo(409);
		emre.postJson("/api/v1/incidents/1/acknowledge", "{}");

		assertThat(body(emre.postJson("/api/v1/incidents/1/updates/preview",
				"{\"stage\":\"INVESTIGATING\",\"internalNote\":\"x\",\"publicMessage\":\"Bize ali@example.com yazın\"}")))
			.contains("\"personalDataWarning\":true");
		MvcResult personal = emre.postJson("/api/v1/incidents/1/updates",
				"{\"stage\":\"INVESTIGATING\",\"internalNote\":\"x\",\"publicMessage\":\"Sipariş 12345678901 etkilendi\"}");
		assertThat(personal.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(personal)).contains("publicMessage");
		MvcResult invalid = emre.postJson("/api/v1/incidents/1/updates", "{\"stage\":\"RESOLVED\",\"internalNote\":\"\"}");
		assertThat(invalid.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(invalid)).contains("stage").contains("internalNote");

		MvcResult ok = emre.postJson("/api/v1/incidents/1/updates", update);
		assertThat(ok.getResponse().getStatus()).as(body(ok)).isEqualTo(200);
		assertThat(status(1)).isEqualTo("IDENTIFIED");
		assertThat(serviceStatus()).isEqualTo("PARTIAL_OUTAGE");
		assertThat(timeline(1)).contains("Emre Kaya: Aşama Neden Belirlendi. Not: Veritabanı bağlantı havuzu doldu.",
				"Etki düzeyi: Kısmi Kesinti");
		assertThat(this.data.jdbc()
			.queryForObject("select public_message from timeline_entry where type = 'STAGE_CHANGED'", String.class))
			.isEqualTo("Sorunun nedeni belirlendi, düzeltme uygulanıyor.");
		assertThat(body(ok)).contains("\"lastPublicMessage\":{\"message\":\"Sorunun nedeni belirlendi");

		MvcResult confirmed = emre.postJson("/api/v1/incidents/1/updates",
				"{\"stage\":\"MONITORING\",\"internalNote\":\"İzleniyor\",\"publicMessage\":\"Sipariş 12345678901 düzeldi\",\"personalDataConfirmed\":true}");
		assertThat(confirmed.getResponse().getStatus()).isEqualTo(200);

		assertThat(login("deniz@example.com").postJson("/api/v1/incidents/1/updates", update).getResponse().getStatus())
			.isEqualTo(403);
		assertThat(login("sup@example.com").postJson("/api/v1/incidents/1/updates", update).getResponse().getStatus())
			.isEqualTo(200);
	}

	@Test
	@DisplayName("S11 FR-4.6.1-7 BR-6 kapatma: önce üstlenilmeli; RESOLVED, servis Çalışıyor, kapanış mesajı; aynı parmak izi yeni olay açar")
	void s11Close() throws Exception {
		fire("fp-1");
		emailToken();
		Browser emre = login("emre@example.com");
		String close = "{\"resolutionNote\":\"Bağlantı havuzu büyütüldü.\"}";
		MvcResult early = emre.postJson("/api/v1/incidents/1/close", close);
		assertThat(early.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(early)).contains("Önce olayı üstlenin.");
		emre.postJson("/api/v1/incidents/1/acknowledge", "{}");
		assertThat(emre.postJson("/api/v1/incidents/1/close", "{\"resolutionNote\":\"kısa\"}").getResponse().getStatus())
			.isEqualTo(400);
		assertThat(serviceStatus()).isEqualTo("MAJOR_OUTAGE");

		this.clock.advance(Duration.ofMinutes(42));
		MvcResult ok = emre.postJson("/api/v1/incidents/1/close", close);
		assertThat(ok.getResponse().getStatus()).as(body(ok)).isEqualTo(200);
		assertThat(body(ok)).contains("\"resolveSeconds\":2520");
		assertThat(status(1)).isEqualTo("RESOLVED");
		assertThat(serviceStatus()).isEqualTo("OPERATIONAL");
		assertThat(this.data.jdbc()
			.queryForObject("select public_message from timeline_entry where type = 'RESOLVED'", String.class))
			.isEqualTo("Sorun giderildi. Servis normal çalışıyor.");
		MvcResult after = emre.postJson("/api/v1/incidents/1/updates",
				"{\"stage\":\"MONITORING\",\"internalNote\":\"geç not\"}");
		assertThat(after.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(after)).contains("Olay bu arada kapatıldı.");
		assertThat(body(emre.get("/api/v1/incidents"))).contains("\"total\":0");

		fire("fp-1");
		assertThat(this.data.count("select count(*) from incident where fingerprint = 'fp-1'")).isEqualTo(2);
		assertThat(status(2)).isEqualTo("TRIGGERED");
	}

}
