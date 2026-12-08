package com.alertflow.notification;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.quartz.impl.matchers.GroupMatcher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import com.alertflow.admin.IntegrationType;
import com.alertflow.admin.Role;
import com.alertflow.admin.ServiceAdminService;
import com.alertflow.escalation.PolicyService;
import com.alertflow.support.Alarms;
import com.alertflow.support.Browser;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.FakeTelegram;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Telegram bildirimi, bağlama ve "Üstlen" düğmesi (PRD 6.6, 7.1, 7.4; S6). Bot API yerine {@link FakeTelegram};
 * güncellemeler {@link TelegramUpdateHandler}'a doğrudan verilir. Emre Kaya'nın sohbet kimliği 1001.
 */
@IntegrationTest
class TelegramIntegrationTest {

	private static final long EMRE_CHAT = 1001;

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	CapturingMailSender mail;

	@Autowired
	FakeTelegram telegram;

	@Autowired
	TelegramUpdateHandler handler;

	@Autowired
	ServiceAdminService services;

	@Autowired
	PolicyService policies;

	@Autowired
	Scheduler scheduler;

	@Autowired
	JsonMapper json;

	long admin;

	long emre;

	long supervisor;

	long service;

	String key;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.admin = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.emre = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		this.supervisor = this.data.user("sup@example.com", Role.SUPERVISOR);
		this.data.rename(this.emre, "Emre", "Kaya");
		this.data.rename(this.supervisor, "Selin", "Demir");
		long team = this.data.team("Backend", this.emre);
		this.data.rotation(team, "2026-12-14", this.emre);
		ServiceAdminService.WithKey created = this.services.create(new ServiceAdminService.ServiceCommand("Sipariş API",
				null, team, IntegrationType.ALERTMANAGER, true), this.admin);
		this.service = created.service().getId();
		this.key = created.key();
	}

	private void fire(String fingerprint) throws Exception {
		assertThat(Alarms.alertmanager(this.mvc, this.key, "critical", "firing", fingerprint).getResponse().getStatus())
			.isEqualTo(202);
	}

	private void update(String json) {
		this.handler.handle(this.json.readTree(json));
	}

	private void message(long chatId, String text) {
		update("{\"update_id\":1,\"message\":{\"chat\":{\"id\":" + chatId + ",\"type\":\"private\"},\"text\":\"" + text
				+ "\"}}");
	}

	private void callback(long fromId, String data) {
		update("{\"update_id\":2,\"callback_query\":{\"id\":\"cb-1\",\"from\":{\"id\":" + fromId + "},\"data\":\"" + data
				+ "\"}}");
	}

	private String lastText(long chatId) {
		List<FakeTelegram.Sent> sent = this.telegram.to(chatId);
		return sent.isEmpty() ? null : sent.get(sent.size() - 1).text();
	}

	private List<String> timeline(long number) {
		return this.data.jdbc()
			.queryForList("select t.description from timeline_entry t join incident i on i.id = t.incident_id "
					+ "where i.number = ? order by t.id", String.class, number);
	}

	private String linkCode(String email) throws Exception {
		Browser b = new Browser(this.mvc);
		b.login(email, TestData.PASSWORD);
		String body = b.postJson("/api/v1/me/telegram/link-code", "{}").getResponse().getContentAsString();
		Matcher m = Pattern.compile("\"code\":\"(\\d{6})\"").matcher(body);
		assertThat(m.find()).as(body).isTrue();
		return m.group(1);
	}

	@Test
	@DisplayName("S6 FR-4.4.1 FR-4.4.3 FR-4.4.6 FR-4.4.7 FR-4.4.9 Telegram düğmesiyle üstlenme: işler silinir, mesaj güncellenir, diğer alıcıya bilgi gider")
	void s6AcknowledgeViaTelegram() throws Exception {
		this.data.linkTelegram(this.emre, EMRE_CHAT);
		this.policies.update(this.service, 0, List.of(new PolicyService.LevelCommand(1, Set.of()),
				new PolicyService.LevelCommand(30, Set.of(this.supervisor))), false, this.admin);
		fire("fp-1");

		await().atMost(Duration.ofSeconds(10)).until(() -> this.telegram.to(EMRE_CHAT).size() == 1);
		FakeTelegram.Sent sent = this.telegram.to(EMRE_CHAT).get(0);
		assertThat(sent.text()).startsWith("[KRİTİK] OLY-1\nSipariş API\n")
			.contains("Açılış: 21.12.2026 03:00")
			.endsWith("/olaylar/1");
		assertThat(("ack:" + sent.ackToken()).length()).isLessThanOrEqualTo(64);
		await().atMost(Duration.ofSeconds(10)).until(() -> this.mail.to("sup@example.com").size() == 1);
		await().atMost(Duration.ofSeconds(5))
			.until(() -> timeline(1).contains("Bildirim gönderildi: E. Kaya (Telegram, e-posta)"));

		callback(9999, "ack:" + sent.ackToken());
		assertThat(this.telegram.answers()).last().isEqualTo("Bu sayfayı görüntüleme yetkiniz yok");
		assertThat(this.data.count("select count(*) from incident where status = 'TRIGGERED'")).isEqualTo(1);

		callback(EMRE_CHAT, "ack:" + sent.ackToken());
		assertThat(this.telegram.answers()).last().isEqualTo("Olay üstlenildi.");
		assertThat(this.data.count("select count(*) from incident where status = 'ACKNOWLEDGED' and acknowledged_by = ? "
				+ "and acknowledged_at is not null", this.emre)).isEqualTo(1);
		assertThat(this.scheduler.getJobKeys(GroupMatcher.jobGroupEquals("incident-1"))).isEmpty();
		assertThat(this.telegram.edits()).singleElement().satisfies(e -> {
			assertThat(e.chatId()).isEqualTo(EMRE_CHAT);
			assertThat(e.messageId()).isEqualTo(sent.messageId());
			assertThat(e.text()).startsWith("OLY-1 sizin tarafınızdan üstlenildi (03:00).\nOlayı görüntüle: ");
		});
		List<CapturingMailSender.Mail> info = this.mail.to("sup@example.com");
		assertThat(info).hasSize(2);
		assertThat(info.get(1).subject()).isEqualTo("[AlertFlow] OLY-1 üstlenildi");
		assertThat(info.get(1).text()).contains("OLY-1, Emre Kaya tarafından üstlenildi (03:00).");
		assertThat(timeline(1)).contains("Üstlendi: Emre Kaya (Telegram)");

		callback(EMRE_CHAT, "ack:" + sent.ackToken());
		assertThat(this.telegram.answers()).last()
			.isEqualTo("Bağlantının süresi doldu. Olayı panelden üstlenebilirsiniz.");
	}

	@Test
	@DisplayName("FR-4.1.7 FR-4.1.8 FR-4.1.9 4.1-A1 bağlama kodu, /start, yalnızca özel sohbet, 5 hatalı denemede kilit, /ayril")
	void linking() throws Exception {
		message(5005, "/start");
		assertThat(lastText(5005)).isEqualTo("AlertFlow'a hoş geldiniz. Paneldeki 6 haneli bağlama kodunu gönderin.");

		String code = linkCode("emre@example.com");
		update("{\"update_id\":3,\"message\":{\"chat\":{\"id\":-77,\"type\":\"group\"},\"text\":\"" + code + "\"}}");
		assertThat(this.telegram.to(-77)).isEmpty();
		message(5005, code);
		assertThat(lastText(5005)).isEqualTo("Telegram bağlandı.");
		assertThat(this.data.count("select count(*) from app_user where id = ? and telegram_chat_id = 5005", this.emre))
			.isEqualTo(1);
		message(5005, code);
		assertThat(lastText(5005)).isEqualTo("Kod geçersiz veya süresi dolmuş. Panelden yeni kod alın.");

		String supCode = linkCode("sup@example.com");
		String wrong = String.format("%06d", (Integer.parseInt(supCode) + 1) % 1_000_000);
		for (int i = 0; i < 5; i++) {
			message(6006, wrong);
		}
		message(6006, supCode);
		assertThat(lastText(6006)).isEqualTo("Çok fazla hatalı deneme. 10 dakika sonra tekrar deneyin.");
		assertThat(this.data.count("select count(*) from app_user where telegram_chat_id = 6006")).isZero();

		message(5005, "/ayril");
		assertThat(lastText(5005)).isEqualTo("Telegram bağlantısı kaldırıldı.");
		assertThat(this.data.count("select count(*) from app_user where telegram_chat_id is not null")).isZero();
	}

	@Test
	@DisplayName("FR-4.3.8 4.3-A4 Telegram hatası yeniden denenir; hep başarısızsa FAILED, e-posta gittiği için kişi ulaşılamaz sayılmaz")
	void telegramRetry() throws Exception {
		this.data.linkTelegram(this.emre, EMRE_CHAT);
		this.policies.update(this.service, 0, List.of(new PolicyService.LevelCommand(30, Set.of())), true, this.admin);

		this.telegram.failNext(1);
		fire("fp-1");
		await().atMost(Duration.ofSeconds(15)).until(() -> this.telegram.to(EMRE_CHAT).size() == 1);
		await().atMost(Duration.ofSeconds(5))
			.until(() -> timeline(1).contains("Bildirim gönderildi: E. Kaya (Telegram)"));
		assertThat(timeline(1)).contains("Bildirim gönderildi: E. Kaya (e-posta)");

		this.telegram.failNext(4);
		fire("fp-2");
		await().atMost(Duration.ofSeconds(20))
			.until(() -> timeline(2).contains("Bildirim başarısız: E. Kaya (Telegram)"));
		assertThat(this.data.count("select count(*) from notification n join incident i on i.id = n.incident_id "
				+ "where i.number = 2 and n.channel = 'TELEGRAM' and n.status = 'FAILED'")).isEqualTo(1);
		assertThat(timeline(2)).doesNotContain("Kişiye ulaşılamadı: E. Kaya");
	}

}
