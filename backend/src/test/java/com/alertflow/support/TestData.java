package com.alertflow.support;

import java.sql.Timestamp;
import java.util.Locale;

import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.alertflow.admin.Role;
import com.alertflow.auth.LoginRateLimiter;
import com.alertflow.statuspage.SubscriptionRateLimiter;

/** Test verisi: tabloları temizler, kullanıcı ekler. */
public class TestData {

	public static final String PASSWORD = "Parola12345";

	private final JdbcTemplate jdbc;

	private final PasswordEncoder encoder;

	private final MutableClock clock;

	private final CapturingMailSender mail;

	private final Scheduler scheduler;

	private final FakeTelegram telegram;

	private final LoginRateLimiter rateLimiter;

	private final SubscriptionRateLimiter subscriptionRateLimiter;

	private String passwordHash;

	private String tables;

	TestData(JdbcTemplate jdbc, PasswordEncoder encoder, MutableClock clock, CapturingMailSender mail,
			Scheduler scheduler, FakeTelegram telegram, LoginRateLimiter rateLimiter, SubscriptionRateLimiter subscriptionRateLimiter) {
		this.telegram = telegram;
		this.rateLimiter = rateLimiter;
		this.subscriptionRateLimiter = subscriptionRateLimiter;
		this.scheduler = scheduler;
		this.jdbc = jdbc;
		this.encoder = encoder;
		this.clock = clock;
		this.mail = mail;
	}

	/** Uygulama tablolarını (Flyway ve Quartz hariç) boşaltır, saati ve gelen kutusunu sıfırlar. */
	public void reset() {
		this.clock.set(TestSupportConfiguration.START);
		try {
			// Önceki testin bekleyen yükseltme işleri bu testin verisine dokunmasın.
			this.scheduler.clear();
			if (this.scheduler.isInStandbyMode()) {
				this.scheduler.start();
			}
		}
		catch (SchedulerException ex) {
			throw new IllegalStateException(ex);
		}
		this.mail.clear();
		this.telegram.clear();
		this.rateLimiter.reset();
		this.subscriptionRateLimiter.reset();
		if (this.tables == null) {
			this.tables = String.join(", ", this.jdbc.queryForList("""
					select tablename from pg_tables where schemaname = 'public'
					and tablename <> 'flyway_schema_history' and tablename not like 'qrtz%'
					""", String.class));
		}
		truncate();
		this.jdbc.execute("alter sequence incident_number_seq restart");
	}

	/**
	 * Önceki testten kalan ve o an çalışan bir iş (yükseltme, bildirim) aynı tablolara dokunursa TRUNCATE deadlock'a
	 * düşebilir; PostgreSQL bir tarafı iptal eder. Bu durumda kısa bir bekleyişten sonra yeniden denenir.
	 */
	private void truncate() {
		for (int attempt = 1;; attempt++) {
			try {
				this.jdbc.execute("truncate " + this.tables + " restart identity cascade");
				return;
			}
			catch (PessimisticLockingFailureException ex) {
				if (attempt == 5) {
					throw ex;
				}
				try {
					Thread.sleep(200L * attempt);
				}
				catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					throw ex;
				}
			}
		}
	}

	public long team(String name, long... memberIds) {
		Long id = this.jdbc.queryForObject("insert into team (name, created_at) values (?, ?) returning id", Long.class,
				name, Timestamp.from(this.clock.instant()));
		for (long m : memberIds) {
			this.jdbc.update("insert into team_member (team_id, user_id) values (?, ?)", id, m);
		}
		return id;
	}

	public void rename(long userId, String firstName, String lastName) {
		this.jdbc.update("update app_user set first_name = ?, last_name = ? where id = ?", firstName, lastName, userId);
	}

	/** Pazartesi 09:00 devirli rotasyon; {@code startDate} bir Pazartesi olmalı. */
	public void rotation(long teamId, String startDate, long... members) {
		Long id = this.jdbc.queryForObject("""
				insert into rotation_version (team_id, handover_day, handover_time, start_date, effective_from)
				values (?, 1, '09:00', ?::date, '2026-01-01T00:00:00Z') returning id""", Long.class, teamId, startDate);
		for (int i = 0; i < members.length; i++) {
			this.jdbc.update("insert into rotation_member (rotation_version_id, position, user_id) values (?, ?, ?)", id, i,
					members[i]);
		}
	}

	public void swap(long teamId, String startsAt, String endsAt, long replacement) {
		this.jdbc.update("""
				insert into shift_swap (team_id, starts_at, ends_at, replacement_user_id, created_at)
				values (?, ?::timestamptz, ?::timestamptz, ?, now())""", teamId, startsAt, endsAt, replacement);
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

	public void linkTelegram(long userId, long chatId) {
		this.jdbc.update("update app_user set telegram_chat_id = ? where id = ?", chatId, userId);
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
