package com.alertflow.common;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.alertflow.support.Browser;
import com.alertflow.support.IntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class SchemaAndInfrastructureIntegrationTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	MockMvc mvc;

	@Autowired
	org.quartz.Scheduler scheduler;

	@Test
	@DisplayName("OR-2 Flyway V1 tüm uygulama tablolarını, V2 Quartz tablolarını oluşturur")
	void flywayCreatesAllTables() {
		List<String> tables = this.jdbc.queryForList(
				"select table_name from information_schema.tables where table_schema = 'public'", String.class);
		assertThat(tables).contains("app_user", "user_role", "team", "team_member", "monitored_service",
				"escalation_policy", "escalation_level", "escalation_level_target", "rotation_version",
				"rotation_member", "shift_swap", "incident", "alert", "timeline_entry", "notification", "ack_token",
				"incident_report", "report_action", "subscriber", "subscriber_service", "one_time_token",
				"telegram_link_code", "audit_log");
		assertThat(tables.stream().filter(t -> t.startsWith("qrtz_")).count()).isEqualTo(11);
		assertThat(this.jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
			.isEqualTo(2);
	}

	@Test
	@DisplayName("OR-4 BR-6 açık olaylarda servis ve parmak izi için kısmi benzersiz dizin vardır")
	void openFingerprintIndexExists() {
		String def = this.jdbc.queryForObject(
				"select indexdef from pg_indexes where indexname = 'ux_incident_open_fingerprint'", String.class);
		assertThat(def).contains("UNIQUE").contains("service_id, fingerprint").contains("RESOLVED");
	}

	@Test
	@DisplayName("IF-2 Quartz JDBC iş deposuyla çalışır")
	void quartzUsesJdbcStore() throws Exception {
		var meta = this.scheduler.getMetaData();
		assertThat(meta.isJobStoreSupportsPersistence()).isTrue();
		assertThat(meta.isJobStoreClustered()).isFalse();
		assertThat(meta.isStarted()).isTrue();
	}

	@Test
	@DisplayName("QA-4 /actuator/health herkese açıktır ve yalnızca durum döner")
	void healthIsPublic() throws Exception {
		MvcResult r = new Browser(this.mvc).get("/actuator/health");
		assertThat(r.getResponse().getStatus()).isEqualTo(200);
		assertThat(r.getResponse().getContentAsString()).isEqualTo("{\"status\":\"UP\"}");
	}

	@Test
	@DisplayName("PRD 9 diğer actuator uçları kapalıdır")
	void otherActuatorEndpointsClosed() throws Exception {
		assertThat(new Browser(this.mvc).get("/actuator/env").getResponse().getStatus()).isIn(401, 403, 404);
	}

}
