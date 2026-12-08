package com.alertflow.support;

import java.sql.Timestamp;
import java.util.Locale;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.alertflow.admin.Role;

/** Test verisi: tabloları temizler, kullanıcı ekler. */
public class TestData {

	public static final String PASSWORD = "Parola12345";

	private final JdbcTemplate jdbc;

	private final PasswordEncoder encoder;

	private final MutableClock clock;

	private final CapturingMailSender mail;

	private String passwordHash;

	private String tables;

	TestData(JdbcTemplate jdbc, PasswordEncoder encoder, MutableClock clock, CapturingMailSender mail) {
		this.jdbc = jdbc;
		this.encoder = encoder;
		this.clock = clock;
		this.mail = mail;
	}

	/** Uygulama tablolarını (Flyway ve Quartz hariç) boşaltır, saati ve gelen kutusunu sıfırlar. */
	public void reset() {
		this.clock.set(TestSupportConfiguration.START);
		this.mail.clear();
		if (this.tables == null) {
			this.tables = String.join(", ", this.jdbc.queryForList("""
					select tablename from pg_tables where schemaname = 'public'
					and tablename <> 'flyway_schema_history' and tablename not like 'qrtz%'
					""", String.class));
		}
		this.jdbc.execute("truncate " + this.tables + " restart identity cascade");
	}

	public long team(String name, long... memberIds) {
		Long id = this.jdbc.queryForObject("insert into team (name, created_at) values (?, ?) returning id", Long.class,
				name, Timestamp.from(this.clock.instant()));
		for (long m : memberIds) {
			this.jdbc.update("insert into team_member (team_id, user_id) values (?, ?)", id, m);
		}
		return id;
	}

	public JdbcTemplate jdbc() {
		return this.jdbc;
	}

	public long user(String email, Role... roles) {
		return user(email, "ACTIVE", roles);
	}

	public long user(String email, String status, Role... roles) {
		if (this.passwordHash == null) {
			this.passwordHash = this.encoder.encode(PASSWORD);
		}
		Long id = this.jdbc.queryForObject("""
				insert into app_user (first_name, last_name, email, password_hash, status, created_at)
				values (?, ?, ?, ?, ?, ?) returning id
				""", Long.class, "Ayşe", "Yılmaz", email.toLowerCase(Locale.ROOT), this.passwordHash, status,
				Timestamp.from(this.clock.instant()));
		for (Role role : roles) {
			this.jdbc.update("insert into user_role (user_id, role) values (?, ?)", id, role.name());
		}
		return id;
	}

	public void setStatus(long userId, String status) {
		this.jdbc.update("update app_user set status = ? where id = ?", status, userId);
	}

	public void removeRole(long userId, Role role) {
		this.jdbc.update("delete from user_role where user_id = ? and role = ?", userId, role.name());
	}

	public int count(String sql, Object... args) {
		Integer n = this.jdbc.queryForObject(sql, Integer.class, args);
		return n == null ? 0 : n;
	}

}
