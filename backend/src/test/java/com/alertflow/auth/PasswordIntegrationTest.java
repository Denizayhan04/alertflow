package com.alertflow.auth;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

@IntegrationTest
class PasswordIntegrationTest {

	private static final Pattern LINK = Pattern.compile("/parola-sifirla\\?t=([A-Za-z0-9_-]+)");

	private static final String NEW_PASSWORD = "YeniParola2026";

	@Autowired
	MockMvc mvc;

	@Autowired
	TestData data;

	@Autowired
	MutableClock clock;

	@Autowired
	CapturingMailSender mail;

	@Autowired
	LoginRateLimiter rateLimiter;

	@BeforeEach
	void setUp() {
		this.data.reset();
		this.rateLimiter.reset();
	}

	private String requestReset(Browser b, String email) throws Exception {
		MvcResult r = b.postJson("/api/v1/public/password-reset/request", "{\"email\":\"" + email + "\"}");
		return r.getResponse().getStatus() + "|" + r.getResponse().getContentAsString();
	}

	private String tokenFromMail(String email) {
		Matcher m = LINK.matcher(this.mail.to(email).getLast().text());
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	private int confirm(Browser b, String token, String password) throws Exception {
		return b.postJson("/api/v1/public/password-reset/confirm",
				"{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}").getResponse().getStatus();
	}

	@Test
	@DisplayName("FR-4.1.5 parola sıfırlama isteğine adres kayıtlı olsun olmasın aynı yanıt verilir, e-posta yalnızca kayıtlıya gider")
	void sameResponseForUnknownEmail() throws Exception {
		this.data.user("ayse@example.com", Role.ON_CALL_ENGINEER);
		Browser b = new Browser(this.mvc);

		String known = requestReset(b, "ayse@example.com");
		String unknown = requestReset(b, "yok@example.com");

		assertThat(known).isEqualTo(unknown).startsWith("204");
		assertThat(this.mail.sent()).hasSize(1);
		assertThat(this.mail.to("ayse@example.com")).hasSize(1);
	}

	@Test
	@DisplayName("FR-4.1.4 sıfırlama bağlantısı tek kullanımlıktır, yeni parolayla giriş yapılır")
	void resetLinkIsSingleUse() throws Exception {
		this.data.user("ayse@example.com", Role.ON_CALL_ENGINEER);
		Browser b = new Browser(this.mvc);
		requestReset(b, "ayse@example.com");
		String token = tokenFromMail("ayse@example.com");

		assertThat(confirm(b, token, "kisa")).isEqualTo(400);
		assertThat(confirm(b, token, NEW_PASSWORD)).isEqualTo(204);
		assertThat(confirm(b, token, "BaskaParola2026")).isEqualTo(410);

		assertThat(new Browser(this.mvc).login("ayse@example.com", NEW_PASSWORD).getResponse().getStatus())
			.isEqualTo(200);
		assertThat(new Browser(this.mvc).login("ayse@example.com", TestData.PASSWORD).getResponse().getStatus())
			.isEqualTo(401);
	}

	@Test
	@DisplayName("FR-4.1.4 sıfırlama bağlantısı 30 dakika sonra geçersizdir")
	void resetLinkExpiresAfter30Minutes() throws Exception {
		this.data.user("ayse@example.com", Role.ON_CALL_ENGINEER);
		Browser b = new Browser(this.mvc);
		requestReset(b, "ayse@example.com");
		String token = tokenFromMail("ayse@example.com");

		this.clock.advance(Duration.ofMinutes(31));

		assertThat(confirm(b, token, NEW_PASSWORD)).isEqualTo(410);
	}

	@Test
	@DisplayName("FR-4.14.3 Hesabım'da parola değiştirmek için mevcut parola doğru olmalıdır")
	void changePasswordRequiresCurrentPassword() throws Exception {
		this.data.user("ayse@example.com", Role.ON_CALL_ENGINEER);
		Browser b = new Browser(this.mvc);
		b.login("ayse@example.com", TestData.PASSWORD);

		MvcResult wrong = b.postJson("/api/v1/me/password",
				"{\"currentPassword\":\"Yanlis12345\",\"newPassword\":\"" + NEW_PASSWORD + "\"}");
		assertThat(wrong.getResponse().getStatus()).isEqualTo(400);
		assertThat(wrong.getResponse().getContentAsString()).contains("currentPassword");

		MvcResult ok = b.postJson("/api/v1/me/password",
				"{\"currentPassword\":\"" + TestData.PASSWORD + "\",\"newPassword\":\"" + NEW_PASSWORD + "\"}");
		assertThat(ok.getResponse().getStatus()).isEqualTo(204);
		assertThat(new Browser(this.mvc).login("ayse@example.com", NEW_PASSWORD).getResponse().getStatus())
			.isEqualTo(200);
	}

}
