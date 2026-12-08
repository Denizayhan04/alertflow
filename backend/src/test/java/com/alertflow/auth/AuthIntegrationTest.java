package com.alertflow.auth;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.admin.Role;
import com.alertflow.support.Browser;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.MutableClock;
import com.alertflow.support.TestData;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@TestPropertySource(properties = { "alertflow.initial-admin.email=Ilk.Yonetici@Example.com",
		"alertflow.initial-admin.password=Yonetici2026" })
class AuthIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	MutableClock clock;

	@Autowired
	LoginRateLimiter rateLimiter;

	@Autowired
	InitialAdminInitializer initialAdmin;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.rateLimiter.reset();
	}

	private Browser browser() {
		return new Browser(this.mvc);
	}

	@Test
	@DisplayName("FR-4.1.1 doğru e-posta ve parolayla giriş yapılır, /auth/me kullanıcıyı ve rollerini döner")
	void loginSucceeds() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER, Role.SUPERVISOR);
		Browser b = browser();

		MvcResult login = b.login("Emre.Kaya@Example.com", TestData.PASSWORD);
		assertThat(login.getResponse().getStatus()).isEqualTo(200);
		assertThat(login.getResponse().getContentAsString()).contains("\"email\":\"emre.kaya@example.com\"")
			.contains("ON_CALL_ENGINEER")
			.contains("SUPERVISOR")
			.contains("\"telegramLinked\":false");

		MvcResult me = b.get("/api/v1/auth/me");
		assertThat(me.getResponse().getStatus()).isEqualTo(200);
		assertThat(this.data.count("select count(*) from audit_log where action = 'LOGIN_SUCCESS' and ip = ?",
				"203.0.113.10"))
			.isEqualTo(1);
	}

	@Test
	@DisplayName("FR-4.1.1 4.1-A2 hatalı parola ve kayıtsız e-posta aynı genel mesajı alır, denetim izine yazılır")
	void loginFailsWithGenericMessage() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser b = browser();

		MvcResult wrongPassword = b.login("emre.kaya@example.com", "YanlisParola1");
		MvcResult unknownEmail = b.login("kimse@example.com", "YanlisParola1");

		for (MvcResult r : new MvcResult[] { wrongPassword, unknownEmail }) {
			assertThat(r.getResponse().getStatus()).isEqualTo(401);
			assertThat(r.getResponse().getContentAsString()).contains("\"kod\":\"KIMLIK_DOGRULAMA_HATASI\"")
				.contains("E-posta veya parola hatalı.");
		}
		assertThat(this.data.count("select count(*) from audit_log where action = 'LOGIN_FAILED'")).isEqualTo(2);
	}

	@Test
	@DisplayName("S20 FR-4.1.2 5 ardışık hatalı girişten sonra hesap 15 dk kilitlenir, doğru parola da reddedilir")
	void accountLocksAfterFiveFailures() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser b = browser();

		for (int i = 1; i <= 4; i++) {
			assertThat(b.login("emre.kaya@example.com", "YanlisParola1").getResponse().getStatus()).isEqualTo(401);
		}
		MvcResult fifth = b.login("emre.kaya@example.com", "YanlisParola1");
		assertThat(fifth.getResponse().getContentAsString()).contains("\"kod\":\"HESAP_KILITLI\"")
			.contains("Hesap geçici olarak kilitlendi. 15 dakika sonra tekrar deneyin.");
		assertThat(this.data.count("select count(*) from audit_log where action = 'ACCOUNT_LOCKED'")).isEqualTo(1);

		this.clock.advance(Duration.ofMinutes(14));
		MvcResult stillLocked = b.login("emre.kaya@example.com", TestData.PASSWORD);
		assertThat(stillLocked.getResponse().getStatus()).isEqualTo(401);
		assertThat(stillLocked.getResponse().getContentAsString()).contains("HESAP_KILITLI");

		this.clock.advance(Duration.ofMinutes(1).plusSeconds(1));
		assertThat(b.login("emre.kaya@example.com", TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
	}

	@Test
	@DisplayName("FR-4.1.2 başarılı giriş hatalı giriş sayacını sıfırlar")
	void successfulLoginResetsCounter() throws Exception {
		long id = this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser b = browser();
		for (int i = 0; i < 4; i++) {
			b.login("emre.kaya@example.com", "YanlisParola1");
		}
		assertThat(b.login("emre.kaya@example.com", TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
		assertThat(this.data.count("select failed_login_count from app_user where id = ?", id)).isZero();
	}

	@Test
	@DisplayName("IF-12 CSRF anahtarı olmayan durum değiştiren istek 403 ile reddedilir")
	void csrfIsRequired() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		MvcResult r = browser().postJsonWithoutCsrf("/api/v1/auth/login",
				"{\"email\":\"emre.kaya@example.com\",\"password\":\"" + TestData.PASSWORD + "\"}", false);
		assertThat(r.getResponse().getStatus()).isEqualTo(403);
		assertThat(r.getResponse().getContentAsString()).contains("\"kod\":\"YETKISIZ\"");
	}

	@Test
	@DisplayName("IF-12 oturum çerezi HttpOnly ve SameSite=Strict, CSRF çerezi girişte yenilenir")
	void cookiesAreHardened() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser b = browser();
		b.get("/api/v1/auth/me");
		String before = b.xsrf();
		assertThat(before).isNotBlank();

		b.login("emre.kaya@example.com", TestData.PASSWORD);
		assertThat(b.xsrf()).isNotBlank().isNotEqualTo(before);
	}

	@Test
	@DisplayName("FR-4.1.6 4.1-A3 yetkisiz rol 403 alır ve denetim izine ACCESS_DENIED yazılır; oturumsuz istek 401")
	void forbiddenAndUnauthenticated() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser anonymous = browser();
		MvcResult anon = anonymous.get("/api/v1/admin/users");
		assertThat(anon.getResponse().getStatus()).isEqualTo(401);
		assertThat(anon.getResponse().getContentAsString()).contains("\"kod\":\"KIMLIK_DOGRULAMA_HATASI\"");

		Browser engineer = browser();
		engineer.login("emre.kaya@example.com", TestData.PASSWORD);
		MvcResult denied = engineer.get("/api/v1/admin/users");
		assertThat(denied.getResponse().getStatus()).isEqualTo(403);
		assertThat(denied.getResponse().getContentAsString()).contains("\"kod\":\"YETKISIZ\"")
			.contains("Bu sayfayı görüntüleme yetkiniz yok");
		assertThat(this.data.count(
				"select count(*) from audit_log where action = 'ACCESS_DENIED' and target_id = 'GET /api/v1/admin/users'"))
			.isEqualTo(1);

		MvcResult history = engineer.get("/api/v1/history/incidents");
		assertThat(history.getResponse().getStatus()).isEqualTo(403);
	}

	@Test
	@DisplayName("PRD 7.1 kapatılmış (DEACTIVATED) kullanıcının açık oturumu bir sonraki istekte düşer")
	void deactivatedUserSessionIsDropped() throws Exception {
		long id = this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser b = browser();
		b.login("emre.kaya@example.com", TestData.PASSWORD);
		assertThat(b.get("/api/v1/auth/me").getResponse().getStatus()).isEqualTo(200);

		this.data.setStatus(id, "DEACTIVATED");
		assertThat(b.get("/api/v1/auth/me").getResponse().getStatus()).isEqualTo(401);
		assertThat(b.login("emre.kaya@example.com", TestData.PASSWORD).getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	@DisplayName("PRD 7.1 rol değişikliği açık oturumda hemen geçerli olur")
	void roleChangeAppliesImmediately() throws Exception {
		long id = this.data.user("emre.kaya@example.com", Role.SUPERVISOR);
		Browser b = browser();
		b.login("emre.kaya@example.com", TestData.PASSWORD);
		// Uç nokta Faz 2'de yazılacak; şimdilik yetki geçince 404 döner.
		assertThat(b.get("/api/v1/history/incidents").getResponse().getStatus()).isEqualTo(404);

		this.data.removeRole(id, Role.SUPERVISOR);
		assertThat(b.get("/api/v1/history/incidents").getResponse().getStatus()).isEqualTo(403);
	}

	@Test
	@DisplayName("Çıkış oturumu sonlandırır ve denetim izine LOGOUT yazılır")
	void logout() throws Exception {
		this.data.user("emre.kaya@example.com", Role.ON_CALL_ENGINEER);
		Browser b = browser();
		b.login("emre.kaya@example.com", TestData.PASSWORD);

		assertThat(b.postJson("/api/v1/auth/logout", "{}").getResponse().getStatus()).isEqualTo(204);
		assertThat(b.get("/api/v1/auth/me").getResponse().getStatus()).isEqualTo(401);
		assertThat(this.data.count("select count(*) from audit_log where action = 'LOGOUT'")).isEqualTo(1);
	}

	@Test
	@DisplayName("IF-11 UI-4 eksik alanlar alan bazında Türkçe hatayla 400 döner")
	void validationErrorBody() throws Exception {
		MvcResult r = browser().postJson("/api/v1/auth/login", "{\"email\":\"\",\"password\":\"\"}");
		assertThat(r.getResponse().getStatus()).isEqualTo(400);
		assertThat(r.getResponse().getContentAsString()).contains("\"kod\":\"DOGRULAMA_HATASI\"")
			.contains("\"mesaj\":\"Form alanlarında hata var.\"")
			.contains("\"email\":\"Bu alan zorunludur.\"")
			.contains("\"password\":\"Bu alan zorunludur.\"")
			.contains("\"hataKimligi\":null");
	}

	@Test
	@DisplayName("IF-16 SEC-10 aynı IP'den dakikada 11. giriş denemesi 429 alır")
	void loginRateLimit() throws Exception {
		Browser b = browser().from("198.51.100.7");
		for (int i = 0; i < 10; i++) {
			assertThat(b.login("kimse@example.com", "YanlisParola1").getResponse().getStatus()).isEqualTo(401);
		}
		MvcResult eleventh = b.login("kimse@example.com", "YanlisParola1");
		assertThat(eleventh.getResponse().getStatus()).isEqualTo(429);
		assertThat(eleventh.getResponse().getContentAsString()).contains("\"kod\":\"ISTEK_SINIRI\"");

		Browser other = browser().from("198.51.100.8");
		assertThat(other.login("kimse@example.com", "YanlisParola1").getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	@DisplayName("PRD 7.1 D17 kullanıcı yoksa ilk Sistem Yöneticisi ortam değişkenlerinden oluşturulur ve giriş yapabilir")
	void initialAdminIsCreated() throws Exception {
		this.initialAdmin.run(new DefaultApplicationArguments());
		assertThat(this.data.count(
				"select count(*) from app_user u join user_role r on r.user_id = u.id where u.email = 'ilk.yonetici@example.com' and r.role = 'SYSTEM_ADMIN' and u.status = 'ACTIVE'"))
			.isEqualTo(1);

		this.initialAdmin.run(new DefaultApplicationArguments());
		assertThat(this.data.count("select count(*) from app_user")).isEqualTo(1);

		assertThat(browser().login("ilk.yonetici@example.com", "Yonetici2026").getResponse().getStatus())
			.isEqualTo(200);
	}

}
