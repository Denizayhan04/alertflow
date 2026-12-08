package com.alertflow.common.retention;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.alertflow.admin.Role;
import com.alertflow.support.IntegrationTest;
import com.alertflow.support.TestData;
import com.alertflow.support.TestSupportConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/** Saklama süreleri (PRD 11.5). */
@IntegrationTest
class RetentionIntegrationTest {

	private static final Instant NOW = TestSupportConfiguration.START;

	@Autowired
	TestData data;

	@Autowired
	RetentionService retention;

	@BeforeEach
	void setUp() {
		this.data.reset();
	}

	private Timestamp daysAgo(int days) {
		return Timestamp.from(NOW.minus(Duration.ofDays(days)));
	}

	@Test
	@DisplayName("FR-4.14.6 30 günden önce kapatılan hesap anonimleşir, daha yeni kapatılan hesap değişmez")
	void anonymizesDeactivatedUsers() {
		long old = this.data.user("eski@example.com", "DEACTIVATED", Role.ON_CALL_ENGINEER);
		long recent = this.data.user("yeni@example.com", "DEACTIVATED", Role.ON_CALL_ENGINEER);
		this.data.linkTelegram(old, 42L);
		this.data.jdbc().update("update app_user set deactivated_at = ? where id = ?", daysAgo(31), old);
		this.data.jdbc().update("update app_user set deactivated_at = ? where id = ?", daysAgo(29), recent);

		this.retention.run();

		Map<String, Object> o = this.data.jdbc().queryForMap("select * from app_user where id = ?", old);
		assertThat(o).containsEntry("first_name", "Silinmiş")
			.containsEntry("last_name", "kullanıcı")
			.containsEntry("email", "deleted-" + old + "@invalid")
			.containsEntry("status", "ANONYMIZED");
		assertThat(o.get("password_hash")).isNull();
		assertThat(o.get("telegram_chat_id")).isNull();
		assertThat(this.data.count("select count(*) from app_user where id = ? and email = 'yeni@example.com' and status = 'DEACTIVATED'",
				recent))
			.isEqualTo(1);
	}

	@Test
	@DisplayName("PRD 11.5 giriş kayıtları 90 gün, diğer denetim kayıtları 730 gün saklanır; eski rotasyonda kişi bağı kalkar")
	void deletesExpiredAuditAndDetachesOldRotations() {
		long user = this.data.user("emre@example.com", Role.ON_CALL_ENGINEER);
		audit("LOGIN_SUCCESS", daysAgo(91));
		audit("LOGIN_FAILED", daysAgo(89));
		audit("USER_UPDATED", daysAgo(91));
		audit("USER_UPDATED", daysAgo(731));

		long team = this.data.team("Backend", user);
		this.data.rotation(team, "2025-06-02", user);
		this.data.jdbc().update("update rotation_version set effective_to = ?", daysAgo(366));
		this.data.rotation(team, "2026-12-14", user);

		this.retention.run();

		assertThat(this.data.jdbc().queryForList("select action from audit_log order by occurred_at", String.class))
			.containsExactly("USER_UPDATED", "LOGIN_FAILED");
		assertThat(this.data.count("select count(*) from rotation_member where user_id is null")).isEqualTo(1);
		assertThat(this.data.count("select count(*) from rotation_member where user_id = ?", user)).isEqualTo(1);
	}

	private void audit(String action, Timestamp at) {
		this.data.jdbc().update("insert into audit_log (occurred_at, action) values (?, ?)", at, action);
	}

}
