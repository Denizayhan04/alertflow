package com.alertflow.statuspage;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.escalation.PolicyService;
import com.alertflow.incident.IncidentActionService;
import com.alertflow.incident.IncidentStatus;
import com.alertflow.support.Alarms;
import com.alertflow.support.Browser;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

/** Durum sayfası aboneliği (PRD 7.10, S19). */
@IntegrationTest
class SubscriptionIntegrationTest {

	private static final String SUBSCRIBE = "/api/v1/public/subscriptions";

	private static final String ABONE = "abone@example.com";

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
	CapturingMailSender mail;

	@Autowired
	MutableClock clock;

	@Autowired
	JdbcTemplate jdbc;

	long emre;

	long odeme;

	@BeforeEach
	void setUp() throws Exception {
		this.data.reset();
		long admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		long team = this.data.team("Backend", this.emre);
		this.data.rotation(team, "2026-12-14", this.emre);
		this.odeme = service(admin, team, "Ödeme Servisi", "fp-1");
		service(admin, team, "Sipariş API", "fp-2");
		this.actions.acknowledge(1, this.emre);
		this.actions.acknowledge(2, this.emre);
		this.mail.clear();
	}

	private long service(long admin, long team, String name, String fingerprint) throws Exception {
		ServiceAdminService.WithKey created = this.services.create(
				new ServiceAdminService.ServiceCommand(name, null, team, IntegrationType.ALERTMANAGER, true), admin);
		this.policies.update(created.service().getId(), 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true,
				admin);
		assertThat(Alarms.alertmanager(this.mvc, created.key(), "critical", "firing", fingerprint).getResponse()
			.getStatus()).isEqualTo(202);
		return created.service().getId();
	}

	private MvcResult subscribe(Browser b, String email) throws Exception {
		return b.postJson(SUBSCRIBE, """
				{"email":"%s","allServices":false,"serviceIds":[%d],"kvkkAccepted":true}""".formatted(email, this.odeme));
	}

	private void publish(long number, String message) {
		this.actions.update(number, this.emre, new IncidentActionService.UpdateCommand(IncidentStatus.IDENTIFIED, null,
				"Bağlantı havuzu dolu.", message, false));
	}

	private static String token(String text, String path) {
		Matcher m = Pattern.compile(Pattern.quote(path) + "\\?t=([A-Za-z0-9_-]+)").matcher(text);
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	@Test
	@DisplayName("S19 FR-4.10.1-7 istek, onaysız olayda e-posta yok, onay, yalnızca seçilen servis, çıkışta kayıt silinir")
	void subscriptionFlow() throws Exception {
		Browser anon = new Browser(this.mvc);

		// FR-4.10.4: yeni adres ve kayıtlı adres aynı yanıtı alır.
		MvcResult first = subscribe(anon, ABONE);
		assertThat(first.getResponse().getStatus()).isEqualTo(202);
		assertThat(this.mail.to(ABONE)).hasSize(1);
		String confirmToken = token(this.mail.to(ABONE).get(0).text(), "/durum/abonelik-onay");
		MvcResult again = subscribe(anon, ABONE);
		assertThat(again.getResponse().getStatus()).isEqualTo(first.getResponse().getStatus());
		assertThat(again.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
		// Yeni bağlantı eskisini geçersiz kılar; son e-postadaki bağlantı kullanılır.
		confirmToken = token(this.mail.to(ABONE).get(1).text(), "/durum/abonelik-onay");

		// FR-4.10.3: onaylanmamış aboneliğe bildirim gitmez.
		this.mail.clear();
		publish(1, "Ödeme servisinde yavaşlık var, inceliyoruz.");
		assertThat(this.mail.to(ABONE)).isEmpty();

		assertThat(anon.postJson(SUBSCRIBE + "/confirm", "{\"token\":\"" + confirmToken + "\"}").getResponse()
			.getStatus()).isEqualTo(204);
		// FR-4.10.2: tek kullanımlık.
		assertThat(anon.postJson(SUBSCRIBE + "/confirm", "{\"token\":\"" + confirmToken + "\"}").getResponse()
			.getStatus()).isEqualTo(410);

		// FR-4.10.7, FR-4.5.8: yalnızca seçilen servisin kamuya açık mesajı gelir; iç not yok (BR-10).
		publish(2, "Sipariş API yavaş.");
		publish(1, "Neden bulundu, düzeltme yayında.");
		List<CapturingMailSender.Mail> received = this.mail.to(ABONE);
		assertThat(received).hasSize(1);
		CapturingMailSender.Mail update = received.get(0);
		assertThat(update.subject()).isEqualTo("[AlertFlow Durum] Ödeme Servisi: Neden Belirlendi");
		assertThat(update.text()).contains("Neden bulundu, düzeltme yayında.").doesNotContain("Bağlantı havuzu dolu");
		// FR-4.10.5: çıkış bağlantısı ve tek tıklama başlığı.
		String unsubscribe = token(update.text(), "/durum/abonelik-iptal");
		assertThat(update.listUnsubscribe()).endsWith("/api/v1/public/subscriptions/unsubscribe/" + unsubscribe + ">");

		// FR-4.6.6: kapanış mesajı da gider.
		this.actions.close(1, this.emre, new IncidentActionService.CloseCommand("Bağlantı havuzu büyütüldü.", null));
		assertThat(this.mail.to(ABONE)).hasSize(2);
		assertThat(this.mail.to(ABONE).get(1).subject()).isEqualTo("[AlertFlow Durum] Ödeme Servisi: Kapatıldı");

		// FR-4.10.6: e-posta istemcisinin tek tıklamalı POST'u kaydı siler.
		assertThat(anon.get(SUBSCRIBE + "/unsubscribe/" + unsubscribe).getResponse().getContentAsString())
			.contains(ABONE);
		assertThat(anon.postJson(SUBSCRIBE + "/unsubscribe/" + unsubscribe, "{}").getResponse().getStatus())
			.isEqualTo(204);
		assertThat(this.jdbc.queryForObject("select count(*) from subscriber", Long.class)).isZero();
	}

	@Test
	@DisplayName("4.10-A1 4.10-A3 FR-4.10.3 eksik alanlar 400; süresi dolan bağlantı 410; onaysız kayıt temizlenir")
	void validationExpiryAndCleanup(@Autowired SubscriptionService subscriptions) throws Exception {
		Browser anon = new Browser(this.mvc);
		MvcResult invalid = anon.postJson(SUBSCRIBE,
				"{\"email\":\"gecersiz\",\"allServices\":false,\"serviceIds\":[],\"kvkkAccepted\":false}");
		assertThat(invalid.getResponse().getStatus()).isEqualTo(400);
		assertThat(invalid.getResponse().getContentAsString()).contains("\"email\"", "\"serviceIds\"", "\"kvkkAccepted\"");

		subscribe(anon, ABONE);
		String confirmToken = token(this.mail.to(ABONE).get(0).text(), "/durum/abonelik-onay");
		this.clock.advance(Duration.ofHours(25));
		MvcResult expired = anon.postJson(SUBSCRIBE + "/confirm", "{\"token\":\"" + confirmToken + "\"}");
		assertThat(expired.getResponse().getStatus()).isEqualTo(410);
		assertThat(expired.getResponse().getContentAsString()).contains("lütfen yeniden abone olun");

		assertThat(subscriptions.deleteExpiredUnconfirmed()).isEqualTo(1);
	}

	@Test
	@DisplayName("4.10-A5 IF-16 abonelik formu IP başına saatte 5 istek; altıncısı 429")
	void rateLimit() throws Exception {
		Browser anon = new Browser(this.mvc).from("203.0.113.9");
		for (int i = 0; i < 5; i++) {
			assertThat(subscribe(anon, "kisi" + i + "@example.com").getResponse().getStatus()).isEqualTo(202);
		}
		assertThat(subscribe(anon, "kisi5@example.com").getResponse().getStatus()).isEqualTo(429);
	}

}
