package com.alertflow.admin;

import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.common.error.ApiException;
import com.alertflow.support.Browser;
import com.alertflow.support.CapturingMailSender;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class AdminIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	MutableClock clock;

	@Autowired
	CapturingMailSender mail;

	@Autowired
	UserAdminService users;

	long adminId;

	Browser admin;

	@BeforeEach
	void setUp() throws Exception {
		this.data.reset();
		this.adminId = this.data.user("admin@example.com", Role.SYSTEM_ADMIN);
		this.admin = login("admin@example.com");
	}

	private Browser login(String email) throws Exception {
		Browser b = browser();
		assertThat(b.login(email, TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
		return b;
	}

	private static String body(MvcResult r) throws Exception {
		return r.getResponse().getContentAsString();
	}

	private static long id(MvcResult r) throws Exception {
		return ((Number) JsonPath.read(body(r), "$.id")).longValue();
	}

	private long createService(String name, long teamId) throws Exception {
		MvcResult r = this.admin.postJson("/api/v1/admin/services", """
				{"name":"%s","teamId":%d,"integrationType":"GENERIC","showOnStatusPage":true}""".formatted(name, teamId));
		assertThat(r.getResponse().getStatus()).as(body(r)).isEqualTo(200);
		return id(r);
	}

	// --- S21

	@Test
	@DisplayName("S21 FR-4.14.7 BR-13 kişi kendi hesabını kapatamaz, son aktif Sistem Yöneticisinin rolü kaldırılamaz (409)")
	void s21SelfAndLastAdminRole() throws Exception {
		MvcResult self = this.admin.postJson("/api/v1/admin/users/" + this.adminId + "/deactivate", "{}");
		assertThat(self.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(self)).contains("Kendi hesabınızı kapatamazsınız.");

		// Bekleyen (PENDING_ACTIVATION) yönetici aktif sayılmaz.
		this.data.user("bekleyen@example.com", "PENDING_ACTIVATION", Role.SYSTEM_ADMIN);
		MvcResult lastRole = this.admin.patch("/api/v1/admin/users/" + this.adminId, """
				{"firstName":"Ayşe","lastName":"Yılmaz","email":"admin@example.com","roles":["SUPERVISOR"]}""");
		assertThat(lastRole.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(lastRole)).contains("Son aktif Sistem Yöneticisinin bu rolü kaldırılamaz.");
	}

	@Test
	@DisplayName("S21 FR-4.14.7 son aktif Sistem Yöneticisi kapatılamaz; ikinci aktif yönetici varken kapatılabilir")
	void s21LastActiveAdmin() {
		long engineer = this.data.user("muh@example.com", Role.ON_CALL_ENGINEER);
		assertThatThrownBy(() -> this.users.deactivate(this.adminId, engineer)).isInstanceOf(ApiException.class)
			.hasMessageContaining("user.lastAdmin");

		long second = this.data.user("ikinci@example.com", Role.SYSTEM_ADMIN);
		this.users.deactivate(this.adminId, second);
		assertThat(this.data.count("select count(*) from app_user where id = ? and status = 'DEACTIVATED'", this.adminId))
			.isEqualTo(1);
	}

	// --- S22

	@Test
	@DisplayName("S22 FR-4.15.4 BR-14 servisi olan ekip silinemez (409)")
	void s22TeamWithServiceCannotBeDeleted() throws Exception {
		long team = this.data.team("Platform");
		createService("Sipariş API", team);
		MvcResult r = this.admin.delete("/api/v1/admin/teams/" + team);
		assertThat(r.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(r)).contains("Önce servisleri başka ekibe taşıyın.");

		long empty = this.data.team("Boş Ekip");
		assertThat(this.admin.delete("/api/v1/admin/teams/" + empty).getResponse().getStatus()).isEqualTo(204);
	}

	@Test
	@DisplayName("S22 FR-4.13.6 olayı olan servis silinemez (409), pasifleştirilebilir")
	void s22ServiceWithIncidentCannotBeDeleted() throws Exception {
		long team = this.data.team("Platform");
		long service = createService("Sipariş API", team);
		this.data.jdbc().update("""
				insert into incident (number, service_id, title, severity, status, fingerprint, source, opened_at)
				values (1, ?, 'Yüksek gecikme', 'CRITICAL', 'RESOLVED', 'fp', 'GENERIC', now())""", service);
		MvcResult r = this.admin.delete("/api/v1/admin/services/" + service);
		assertThat(r.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(r)).contains("Servisi pasifleştirebilirsiniz.");
		assertThat(this.admin.postJson("/api/v1/admin/services/" + service + "/deactivate", "{}").getResponse().getStatus())
			.isEqualTo(200);

		long other = createService("Ödeme API", team);
		assertThat(this.admin.delete("/api/v1/admin/services/" + other).getResponse().getStatus()).isEqualTo(204);
		assertThat(this.data.count("select count(*) from escalation_policy where service_id = ?", other)).isZero();
	}

	// --- Yetki

	@Test
	@DisplayName("PRD 8 /admin uçlarına Nöbetçi Mühendis ve Üst Seviye Yetkili erişemez (403)")
	void adminEndpointsForbiddenForOthers() throws Exception {
		this.data.user("nm@example.com", Role.ON_CALL_ENGINEER);
		this.data.user("sup@example.com", Role.SUPERVISOR);
		for (String email : List.of("nm@example.com", "sup@example.com")) {
			Browser b = login(email);
			assertThat(b.get("/api/v1/admin/users").getResponse().getStatus()).isEqualTo(403);
			assertThat(b.postJson("/api/v1/admin/teams", "{\"name\":\"X Ekibi\"}").getResponse().getStatus()).isEqualTo(403);
			assertThat(b.get("/api/v1/teams").getResponse().getStatus()).isEqualTo(200);
		}
	}

	// --- Kullanıcı ve etkinleştirme

	@Test
	@DisplayName("FR-4.14.1 FR-4.14.2 FR-4.14.3 yeni kullanıcıya etkinleştirme e-postası gider, KVKK onayı ve parola politikasıyla etkinleşir, bağlantı tek kullanımlıktır")
	void createUserAndActivate() throws Exception {
		MvcResult created = this.admin.postJson("/api/v1/admin/users", """
				{"firstName":"Emre","lastName":"Kaya","email":"Emre.Kaya@Example.com","roles":["ON_CALL_ENGINEER","SUPERVISOR"]}""");
		assertThat(created.getResponse().getStatus()).as(body(created)).isEqualTo(200);
		assertThat(body(created)).contains("\"status\":\"PENDING_ACTIVATION\"").contains("emre.kaya@example.com");

		MvcResult duplicate = this.admin.postJson("/api/v1/admin/users", """
				{"firstName":"Emre","lastName":"Kaya","email":"EMRE.KAYA@example.com","roles":["SUPERVISOR"]}""");
		assertThat(duplicate.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(duplicate)).contains("Bu e-posta adresiyle bir hesap var.");

		List<CapturingMailSender.Mail> mails = this.mail.to("emre.kaya@example.com");
		assertThat(mails).hasSize(1);
		String token = token(mails.get(0).text());
		Browser anon = browser();
		assertThat(body(anon.get("/api/v1/public/activation/" + token))).contains("Emre");

		MvcResult noKvkk = anon.postJson("/api/v1/public/activation",
				"{\"token\":\"%s\",\"password\":\"Parola12345\",\"kvkkAccepted\":false}".formatted(token));
		assertThat(noKvkk.getResponse().getStatus()).isEqualTo(400);
		MvcResult weak = anon.postJson("/api/v1/public/activation",
				"{\"token\":\"%s\",\"password\":\"kisa1\",\"kvkkAccepted\":true}".formatted(token));
		assertThat(weak.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(weak)).contains("password");

		assertThat(anon.postJson("/api/v1/public/activation",
				"{\"token\":\"%s\",\"password\":\"YeniParola2026\",\"kvkkAccepted\":true}".formatted(token))
			.getResponse()
			.getStatus()).isEqualTo(204);
		assertThat(browser().login("emre.kaya@example.com", "YeniParola2026").getResponse().getStatus())
			.isEqualTo(200);
		assertThat(this.data.count("select count(*) from app_user where kvkk_accepted_at is not null and email = ?",
				"emre.kaya@example.com"))
			.isEqualTo(1);

		MvcResult reused = anon.postJson("/api/v1/public/activation",
				"{\"token\":\"%s\",\"password\":\"BaskaParola2026\",\"kvkkAccepted\":true}".formatted(token));
		assertThat(reused.getResponse().getStatus()).isEqualTo(410);
	}

	@Test
	@DisplayName("FR-4.14.2 4.14-A2 48 saati geçen bağlantı 410 döner, yeniden gönderilen bağlantı çalışır")
	void expiredActivationAndResend() throws Exception {
		long id = id(this.admin.postJson("/api/v1/admin/users", """
				{"firstName":"Zeynep","lastName":"Demir","email":"zeynep@example.com","roles":["ON_CALL_ENGINEER"]}"""));
		String oldToken = token(this.mail.to("zeynep@example.com").get(0).text());
		this.clock.advance(Duration.ofHours(48).plusSeconds(1));
		assertThat(browser().get("/api/v1/public/activation/" + oldToken).getResponse().getStatus())
			.isEqualTo(410);

		assertThat(this.admin.postJson("/api/v1/admin/users/" + id + "/resend-activation", "{}").getResponse().getStatus())
			.isEqualTo(204);
		String newToken = token(this.mail.to("zeynep@example.com").get(1).text());
		assertThat(browser().get("/api/v1/public/activation/" + newToken).getResponse().getStatus())
			.isEqualTo(200);
	}

	private static String token(String mailText) {
		Matcher m = Pattern.compile("etkinlestir\\?t=([A-Za-z0-9_-]+)").matcher(mailText);
		assertThat(m.find()).as(mailText).isTrue();
		return m.group(1);
	}

	@Test
	@DisplayName("FR-4.14.5 4.14-A3 kapatılan hesap etkisi listelenir; rotasyondan, gelecek takaslardan ve kademe hedeflerinden çıkarılır, giriş yapamaz")
	void deactivationCleansUp() throws Exception {
		long ayse = this.data.user("ayse@example.com", Role.ON_CALL_ENGINEER);
		long mehmet = this.data.user("mehmet@example.com", Role.ON_CALL_ENGINEER);
		long sup = this.data.user("sup@example.com", Role.SUPERVISOR, Role.ON_CALL_ENGINEER);
		long team = this.data.team("Platform", ayse, mehmet, sup);
		long service = createService("Sipariş API", team);
		assertThat(this.admin.put("/api/v1/admin/teams/" + team + "/rotation", """
				{"handoverDay":1,"handoverTime":"09:00","startDate":"2026-12-14","memberUserIds":[%d,%d,%d]}"""
			.formatted(ayse, mehmet, sup)).getResponse().getStatus()).isEqualTo(200);
		assertThat(this.admin.postJson("/api/v1/admin/teams/" + team + "/swaps", """
				{"startsAt":"2026-12-25T09:00","endsAt":"2026-12-26T09:00","replacementUserId":%d}""".formatted(sup))
			.getResponse()
			.getStatus()).isEqualTo(200);
		Browser supBrowser = login("sup@example.com");

		String impact = body(this.admin.get("/api/v1/admin/users/" + sup + "/deactivation-impact"));
		assertThat(impact).contains("Platform ekibinin rotasyonundan çıkarılacak.")
			.contains("Platform ekibindeki gelecek takasları silinecek (1 adet).")
			.contains("Sipariş API · Kademe 2: bu kademede kimse kalmayacak.");

		assertThat(this.admin.postJson("/api/v1/admin/users/" + sup + "/deactivate", "{}").getResponse().getStatus())
			.isEqualTo(204);

		assertThat(this.data.count("select count(*) from rotation_version where team_id = ?", team)).isEqualTo(2);
		assertThat(this.data.count("""
				select count(*) from rotation_member m join rotation_version v on v.id = m.rotation_version_id
				where v.effective_to is null and m.user_id = ?""", sup)).isZero();
		assertThat(this.data.count("select count(*) from shift_swap where replacement_user_id = ?", sup)).isZero();
		assertThat(this.data.count("select count(*) from escalation_level_target where user_id = ?", sup)).isZero();
		assertThat(supBrowser.get("/api/v1/auth/me").getResponse().getStatus()).isEqualTo(401);
		assertThat(browser().login("sup@example.com", TestData.PASSWORD).getResponse().getStatus())
			.isEqualTo(401);
		assertThat(service).isPositive();
	}

	// --- Servis ve anahtar

	@Test
	@DisplayName("FR-4.13.1 FR-4.13.2 FR-4.13.3 FR-4.13.4 anahtar yalnızca bir kez gösterilir, özeti saklanır, yenilenince değişir; aynı ad reddedilir")
	void serviceKey() throws Exception {
		long team = this.data.team("Platform");
		MvcResult created = this.admin.postJson("/api/v1/admin/services", """
				{"name":"Sipariş API","teamId":%d,"integrationType":"ALERTMANAGER","showOnStatusPage":true}""".formatted(team));
		String key = JsonPath.read(body(created), "$.key");
		long id = id(created);
		assertThat(key).startsWith("af_").hasSizeGreaterThan(40);
		assertThat(this.data.jdbc()
			.queryForObject("select key_hash from monitored_service where id = ?", String.class, id))
			.isEqualTo(ServiceAdminService.sha256Hex(key));
		assertThat(body(this.admin.get("/api/v1/admin/services/" + id))).doesNotContain(key)
			.contains("/api/v1/webhooks/alertmanager");

		String rotated = JsonPath.read(body(this.admin.postJson("/api/v1/admin/services/" + id + "/rotate-key", "{}")), "$.key");
		assertThat(rotated).isNotEqualTo(key);
		assertThat(this.data.jdbc()
			.queryForObject("select key_hash from monitored_service where id = ?", String.class, id))
			.isEqualTo(ServiceAdminService.sha256Hex(rotated));

		MvcResult duplicate = this.admin.postJson("/api/v1/admin/services", """
				{"name":"sipariş api","teamId":%d,"integrationType":"GENERIC","showOnStatusPage":false}""".formatted(team));
		assertThat(duplicate.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(duplicate)).contains("Bu adla bir servis zaten tanımlı.");
	}

	// --- Yükseltme kuralı

	@Test
	@DisplayName("FR-4.12.6 yeni servise varsayılan kural: SUPERVISOR varsa 2 kademe, yoksa yalnızca Kademe 1; tekrar 3")
	void defaultPolicy() throws Exception {
		long team = this.data.team("Platform");
		long lone = createService("Tek Kademe", team);
		String p1 = body(this.admin.get("/api/v1/admin/services/" + lone + "/escalation-policy"));
		assertThat((List<?>) JsonPath.read(p1, "$.levels")).hasSize(1);
		assertThat((Integer) JsonPath.read(p1, "$.finalLevelRepeatCount")).isEqualTo(3);

		long sup = this.data.user("sup@example.com", Role.SUPERVISOR);
		long two = createService("İki Kademe", team);
		String p2 = body(this.admin.get("/api/v1/admin/services/" + two + "/escalation-policy"));
		assertThat((List<?>) JsonPath.read(p2, "$.levels")).hasSize(2);
		assertThat((Integer) JsonPath.read(p2, "$.levels[1].waitMinutes")).isEqualTo(5);
		assertThat(((Number) JsonPath.read(p2, "$.levels[1].targets[0].id")).longValue()).isEqualTo(sup);
	}

	@Test
	@DisplayName("FR-4.12.1 FR-4.12.3 FR-4.12.4 FR-4.12.5 FR-4.12.8 kural doğrulaması, eksik sayılar 400 ve tek kademe onayı")
	void policyValidation() throws Exception {
		long sup = this.data.user("sup@example.com", Role.SUPERVISOR);
		long nm = this.data.user("nm@example.com", Role.ON_CALL_ENGINEER);
		long team = this.data.team("Platform");
		long service = createService("Sipariş API", team);
		String url = "/api/v1/admin/services/" + service + "/escalation-policy";

		MvcResult wait = this.admin.put(url, """
				{"finalLevelRepeatCount":3,"levels":[{"waitMinutes":61},{"waitMinutes":5,"targetUserIds":[%d]}]}""".formatted(sup));
		assertThat(body(wait)).contains("Bekleme süresi 1 ile 60 dakika arasında olmalıdır.");
		MvcResult repeat = this.admin.put(url, """
				{"finalLevelRepeatCount":6,"levels":[{"waitMinutes":5},{"waitMinutes":5,"targetUserIds":[%d]}]}""".formatted(sup));
		assertThat(body(repeat)).contains("Tekrar sayısı 0 ile 5 arasında olmalıdır.");
		MvcResult six = this.admin.put(url, "{\"finalLevelRepeatCount\":3,\"levels\":[%s]}"
			.formatted(String.join(",", java.util.Collections.nCopies(6, "{\"waitMinutes\":5,\"targetUserIds\":[" + sup + "]}"))));
		assertThat(body(six)).contains("Kademe sayısı 1 ile 5 arasında olmalıdır.");
		MvcResult empty = this.admin.put(url, """
				{"finalLevelRepeatCount":3,"levels":[{"waitMinutes":5},{"waitMinutes":5,"targetUserIds":[]}]}""");
		assertThat(body(empty)).contains("Kademe 2 için en az bir kişi seçilmelidir.");
		MvcResult notSup = this.admin.put(url, """
				{"finalLevelRepeatCount":3,"levels":[{"waitMinutes":5},{"waitMinutes":5,"targetUserIds":[%d]}]}""".formatted(nm));
		assertThat(notSup.getResponse().getStatus()).isEqualTo(400);

		MvcResult missingWait = this.admin.put(url, """
				{"finalLevelRepeatCount":3,"levels":[{}]}""");
		assertThat(missingWait.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(missingWait)).contains("waitMinutes");
		MvcResult missingRepeat = this.admin.put(url, """
				{"levels":[{"waitMinutes":5}],"confirmSingleLevel":true}""");
		assertThat(missingRepeat.getResponse().getStatus()).isEqualTo(400);
		assertThat(body(missingRepeat)).contains("finalLevelRepeatCount");

		MvcResult single = this.admin.put(url, """
				{"finalLevelRepeatCount":0,"levels":[{"waitMinutes":10}]}""");
		assertThat(single.getResponse().getStatus()).isEqualTo(409);
		assertThat(body(single)).contains("Nöbetçiye ulaşılamazsa olay kimseye yükseltilmeyecek.");
		MvcResult confirmed = this.admin.put(url, """
				{"finalLevelRepeatCount":0,"levels":[{"waitMinutes":10}],"confirmSingleLevel":true}""");
		assertThat(confirmed.getResponse().getStatus()).isEqualTo(200);
		assertThat((List<?>) JsonPath.read(body(confirmed), "$.levels")).hasSize(1);
	}


	private static int ip = 0;

	/** Her tarayıcı ayrı IP: giriş hız sınırı (10/dk) testler arasında birikmesin. */
	private Browser browser() {
		return new Browser(this.mvc).from("198.51.100." + (++ip % 250 + 1));
	}
}
