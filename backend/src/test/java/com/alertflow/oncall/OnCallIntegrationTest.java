package com.alertflow.oncall;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.admin.Role;
import com.alertflow.support.Browser;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Saat: Pazartesi 21.12.2026 03:00 İstanbul (00:00Z). Rotasyon 14.12.2026 Pazartesi 09:00'da başlar; üyeler A, B
 * olduğunda şu an A nöbetçidir, 21.12 09:00'da B'ye devredilir.
 */
@IntegrationTest
class OnCallIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	MutableClock clock;

	@Autowired
	CapturingMailSender mail;

	@Autowired
	OnCallService onCall;

	Browser admin;

	long a;

	long b;

	long c;

	long team;

	@BeforeEach
	void setUp() throws Exception {
		this.data.reset();
		this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.a = this.data.user("a@example.com", Role.ON_CALL_ENGINEER);
		this.b = this.data.user("b@example.com", Role.ON_CALL_ENGINEER);
		this.c = this.data.user("c@example.com", Role.ON_CALL_ENGINEER);
		this.team = this.data.team("Platform", this.a, this.b, this.c);
		this.admin = browser();
		this.admin.login("admin@example.com", TestData.PASSWORD);
	}

	private MvcResult saveRotation(String startDate, boolean confirmGaps, long... members) throws Exception {
		return this.admin.put(rotationUrl(), rotationJson(startDate, confirmGaps, members));
	}

	private String rotationUrl() {
		return "/api/v1/admin/teams/" + this.team + "/rotation";
	}

	private static String rotationJson(String startDate, boolean confirmGaps, long... members) {
		StringBuilder ids = new StringBuilder();
		for (long m : members) {
			ids.append(ids.isEmpty() ? "" : ",").append(m);
		}
		return """
				{"handoverDay":1,"handoverTime":"09:00","startDate":"%s","memberUserIds":[%s],"confirmGaps":%s}"""
			.formatted(startDate, ids, confirmGaps);
	}

	private MvcResult addSwap(String startsAt, String endsAt, long replacement) throws Exception {
		return this.admin.postJson("/api/v1/admin/teams/" + this.team + "/swaps", """
				{"startsAt":"%s","endsAt":"%s","replacementUserId":%d}""".formatted(startsAt, endsAt, replacement));
	}

	private static String body(MvcResult r) throws Exception {
		return r.getResponse().getContentAsString();
	}

	private Long onCallAt(String instant) {
		return this.onCall.onCall(this.team, Instant.parse(instant)).orElse(null);
	}

	@Test
	@DisplayName("FR-4.11.1 FR-4.11.5 rotasyon kaydedilir; takvim şu anki nöbetçiyi ve 4 haftalık vardiyaları gösterir")
	void rotationAndSchedule() throws Exception {
		assertThat(saveRotation("2026-12-14", false, this.a, this.b).getResponse().getStatus()).isEqualTo(200);
		assertThat(onCallAt("2026-12-21T00:00:00Z")).isEqualTo(this.a);
		assertThat(onCallAt("2026-12-21T06:00:00Z")).isEqualTo(this.b);

		Browser engineer = browser();
		engineer.login("a@example.com", TestData.PASSWORD);
		String schedule = body(engineer.get("/api/v1/teams/" + this.team + "/schedule"));
		assertThat(((Number) JsonPath.read(schedule, "$.current.id")).longValue()).isEqualTo(this.a);
		assertThat((String) JsonPath.read(schedule, "$.segments[0].endsAt")).isEqualTo("2026-12-21T09:00:00+03:00");
		assertThat((String) JsonPath.read(schedule, "$.segments[1].source")).isEqualTo("ROTATION");
		assertThat((List<?>) JsonPath.read(schedule, "$.segments")).hasSize(5);
		assertThat((List<?>) JsonPath.read(schedule, "$.gaps")).isEmpty();
	}

	@Test
	@DisplayName("FR-4.11.2 rotasyona yalnızca ekibin aktif Nöbetçi Mühendisleri eklenir; başlangıç tarihi devir günü olmalı")
	void rotationValidation() throws Exception {
		long supervisor = this.data.user("sup@example.com", Role.SUPERVISOR);
		this.data.jdbc().update("insert into team_member (team_id, user_id) values (?, ?)", this.team, supervisor);
		long outsider = this.data.user("dis@example.com", Role.ON_CALL_ENGINEER);
		this.data.setStatus(this.c, "DEACTIVATED");

		for (long bad : new long[] { supervisor, outsider, this.c }) {
			MvcResult r = saveRotation("2026-12-14", true, this.a, bad);
			assertThat(r.getResponse().getStatus()).isEqualTo(400);
			assertThat(body(r)).contains("Rotasyona yalnızca ekibin aktif Nöbetçi Mühendisleri eklenebilir.");
		}
		MvcResult tuesday = saveRotation("2026-12-15", true, this.a);
		assertThat(tuesday.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(tuesday)).contains("Başlangıç tarihi devir günüyle aynı gün olmalıdır.");
	}

	@Test
	@DisplayName("FR-4.11.9 rotasyon değişikliği yeni sürüm ekler, eski sürüm değişmeden kapanır")
	void rotationVersioning() throws Exception {
		saveRotation("2026-12-14", false, this.a, this.b);
		this.clock.advance(Duration.ofDays(1));
		assertThat(saveRotation("2026-12-14", false, this.c, this.a).getResponse().getStatus()).isEqualTo(200);

		assertThat(this.data.count("select count(*) from rotation_version where team_id = ?", this.team)).isEqualTo(2);
		assertThat(this.data.count("""
				select count(*) from rotation_version where team_id = ? and effective_to = '2026-12-22T00:00:00Z'
				and effective_from = '2026-12-21T00:00:00Z'""", this.team)).isEqualTo(1);
		assertThat(this.data.count("""
				select count(*) from rotation_member m join rotation_version v on v.id = m.rotation_version_id
				where v.effective_to is not null and m.user_id in (?, ?)""", this.a, this.b)).isEqualTo(2);
		// Geçmiş değişmez: 21.12 12:00Z'de eski sürüme göre B nöbetteydi.
		assertThat(onCallAt("2026-12-21T12:00:00Z")).isEqualTo(this.b);
		assertThat(onCallAt("2026-12-22T00:00:00Z")).isEqualTo(this.a);
	}

	@Test
	@DisplayName("FR-4.11.6 4.11-A1 4.11-A4 boşluk oluşturan rotasyon 409 ve boşluk listesi döner, onayla kaydedilir; önizleme boşluğu gösterir")
	void rotationGaps() throws Exception {
		MvcResult preview = this.admin.postJson(rotationUrl() + "/preview", rotationJson("2027-01-04", false, this.a));
		assertThat(preview.getResponse().getStatus()).isEqualTo(200);
		assertThat((Object) JsonPath.read(body(preview), "$[0].userId")).isNull();
		assertThat((String) JsonPath.read(body(preview), "$[0].endsAt")).isEqualTo("2027-01-04T09:00:00+03:00");

		MvcResult gap = saveRotation("2027-01-04", false, this.a);
		assertThat(gap.getResponse().getStatus()).isEqualTo(409);
		assertThat((String) JsonPath.read(body(gap), "$.detay.gaps[0].startsAt")).isEqualTo("2026-12-21T03:00:00+03:00");
		assertThat((String) JsonPath.read(body(gap), "$.detay.gaps[0].endsAt")).isEqualTo("2027-01-04T09:00:00+03:00");
		assertThat(this.data.count("select count(*) from rotation_version")).isZero();

		assertThat(saveRotation("2027-01-04", true, this.a).getResponse().getStatus()).isEqualTo(200);
	}

	@Test
	@DisplayName("FR-4.11.3 FR-4.11.4 FR-4.11.7 takas nöbetçiyi değiştirir; yerine geçene ve aralıktaki rotasyon nöbetçilerine e-posta gider")
	void swapOverridesAndNotifies() throws Exception {
		saveRotation("2026-12-14", false, this.a, this.b);
		// 22.12 10:00 - 29.12 10:00 İstanbul: rotasyonda B (28.12 09:00'a kadar) ve A.
		MvcResult swap = addSwap("2026-12-22T10:00", "2026-12-29T10:00", this.c);
		assertThat(swap.getResponse().getStatus()).as(body(swap)).isEqualTo(200);

		assertThat(onCallAt("2026-12-23T00:00:00Z")).isEqualTo(this.c);
		assertThat(onCallAt("2026-12-29T07:00:00Z")).isEqualTo(this.a);
		assertThat(this.mail.sent()).extracting(CapturingMailSender.Mail::to)
			.containsExactlyInAnyOrder("c@example.com", "b@example.com", "a@example.com");
		assertThat(this.mail.to("b@example.com").get(0).text()).contains("22.12.2026 10:00 - 29.12.2026 10:00");
		assertThat(this.data.count("select count(*) from audit_log where action = 'SWAP_CREATED'")).isEqualTo(1);
	}

	@Test
	@DisplayName("4.11-A2 4.11-A3 takas doğrulaması: geçmiş/ters aralık, çakışma ve uygun olmayan kişi reddedilir")
	void swapValidation() throws Exception {
		saveRotation("2026-12-14", false, this.a, this.b);
		MvcResult past = addSwap("2026-12-20T10:00", "2026-12-21T01:00", this.c);
		assertThat(body(past)).contains("Takasın bitiş zamanı başlangıçtan sonra ve gelecekte olmalıdır.");
		MvcResult reversed = addSwap("2026-12-25T10:00", "2026-12-24T10:00", this.c);
		assertThat(reversed.getResponse().getStatus()).isEqualTo(400);

		long supervisor = this.data.user("sup@example.com", Role.SUPERVISOR);
		this.data.jdbc().update("insert into team_member (team_id, user_id) values (?, ?)", this.team, supervisor);
		assertThat(addSwap("2026-12-25T10:00", "2026-12-26T10:00", supervisor).getResponse().getStatus()).isEqualTo(400);

		assertThat(addSwap("2026-12-25T10:00", "2026-12-26T10:00", this.c).getResponse().getStatus()).isEqualTo(200);
		MvcResult overlap = addSwap("2026-12-26T09:00", "2026-12-27T10:00", this.b);
		assertThat(body(overlap)).contains("Bu aralıkta başka bir takas var.");
	}

	@Test
	@DisplayName("PRD 6.4 gelecekteki takas silinir, başlamış takas silinemez (409)")
	void swapDelete() throws Exception {
		saveRotation("2026-12-14", false, this.a, this.b);
		long first = ((Number) JsonPath.read(body(addSwap("2026-12-22T10:00", "2026-12-23T10:00", this.c)), "$.id")).longValue();
		long second = ((Number) JsonPath.read(body(addSwap("2026-12-24T10:00", "2026-12-25T10:00", this.c)), "$.id")).longValue();

		assertThat(this.admin.delete("/api/v1/admin/teams/" + this.team + "/swaps/" + second).getResponse().getStatus())
			.isEqualTo(204);
		this.clock.set(Instant.parse("2026-12-22T08:00:00Z"));
		MvcResult started = this.admin.delete("/api/v1/admin/teams/" + this.team + "/swaps/" + first);
		assertThat(started.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(started)).contains("Başlamış takas silinemez.");
	}

	@Test
	@DisplayName("FR-4.15.3 4.15-A1 ekipten çıkarılan üye rotasyondan ve gelecek takaslardan çıkar; boşluk oluşursa önce 409 döner")
	void removingMemberCleansRotation() throws Exception {
		saveRotation("2026-12-14", false, this.a, this.b);
		addSwap("2026-12-30T10:00", "2026-12-31T10:00", this.c);
		String url = "/api/v1/admin/teams/" + this.team + "/members";

		// C çıkarılınca boşluk yok, takası silinir.
		assertThat(this.admin.put(url, "{\"userIds\":[%d,%d]}".formatted(this.a, this.b)).getResponse().getStatus())
			.isEqualTo(200);
		assertThat(this.data.count("select count(*) from shift_swap")).isZero();

		// B çıkarılınca rotasyon A ile devam eder: boşluk yok, yeni sürümde B yok.
		assertThat(this.admin.put(url, "{\"userIds\":[%d]}".formatted(this.a)).getResponse().getStatus()).isEqualTo(200);
		assertThat(this.data.count("""
				select count(*) from rotation_member m join rotation_version v on v.id = m.rotation_version_id
				where v.effective_to is null and m.user_id = ?""", this.b)).isZero();
		assertThat(onCallAt("2026-12-21T07:00:00Z")).isEqualTo(this.a);

		// Son üye de çıkarılırsa rotasyon boşalır: önce 409 ve boşluk listesi, onayla kaydedilir.
		MvcResult gap = this.admin.put(url, "{\"userIds\":[]}");
		assertThat(gap.getResponse().getStatus()).isEqualTo(409);
		assertThat((List<?>) JsonPath.read(body(gap), "$.detay.gaps")).hasSize(1);
		assertThat(this.admin.put(url, "{\"userIds\":[],\"confirmGaps\":true}").getResponse().getStatus()).isEqualTo(200);
		assertThat(onCallAt("2026-12-21T07:00:00Z")).isNull();
	}


	private static int ip = 0;

	/** Her tarayıcı ayrı IP: giriş hız sınırı (10/dk) testler arasında birikmesin. */
	private Browser browser() {
		return new Browser(this.mvc).from("192.0.2." + (++ip % 250 + 1));
	}
}
