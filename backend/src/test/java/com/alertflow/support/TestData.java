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

	private String passwordHash;

	TestData(JdbcTemplate jdbc, PasswordEncoder encoder, MutableClock clock) {
		this.jdbc = jdbc;
		this.encoder = encoder;
		this.clock = clock;
	}

	public void reset() {
		this.clock.set(TestSupportConfiguration.START);
		this.jdbc.execute("truncate app_user, user_role, audit_log restart identity cascade");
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
