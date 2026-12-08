package com.alertflow.common.retention;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.common.config.AlertFlowProperties;

/**
 * Saklama süreleri (PRD 11.5, QA-10). Birden çok paketin tablosuna dokunduğu için repository yerine parametreli SQL
 * kullanır; böylece paketler arasında bağımlılık oluşmaz (PRD 4.1).
 */
@Service
public class RetentionService {

	private static final Logger log = LoggerFactory.getLogger(RetentionService.class);

	private final JdbcTemplate jdbc;

	private final Clock clock;

	private final AlertFlowProperties.Retention retention;

	RetentionService(JdbcTemplate jdbc, Clock clock, AlertFlowProperties properties) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.retention = properties.retention();
	}

	@Transactional
	public void run() {
		Instant now = this.clock.instant();
		int users = anonymizeDeactivatedUsers(before(now, this.retention.deactivatedUserDays()));
		Timestamp rotationLimit = before(now, this.retention.rotationDays());
		int rotations = this.jdbc.update("""
				update rotation_member set user_id = null where user_id is not null and rotation_version_id in
				  (select id from rotation_version where effective_to < ?)""", rotationLimit);
		int swaps = this.jdbc.update("""
				update shift_swap set replacement_user_id = null, created_by = null
				where ends_at < ? and (replacement_user_id is not null or created_by is not null)""", rotationLimit);
		Timestamp loginLimit = before(now, this.retention.loginDays());
		int logins = this.jdbc.update("""
				delete from audit_log where occurred_at < ?
				and action in ('LOGIN_SUCCESS', 'LOGIN_FAILED', 'LOGOUT', 'ACCOUNT_LOCKED')""", loginLimit);
		Timestamp auditLimit = before(now, this.retention.auditDays());
		int audits = this.jdbc.update("delete from audit_log where occurred_at < ?", auditLimit);
		int timeline = this.jdbc.update("delete from timeline_entry where occurred_at < ?", auditLimit);
		log.info("Saklama işi: {} hesap anonimleşti, {} rotasyon ve {} takas kaydı, {} giriş, {} denetim, {} olay kaydı",
				users, rotations, swaps, logins, audits, timeline);
	}

	/** FR-4.14.6: kapatılan hesabın kişisel verileri silinir, geçmişte "Silinmiş kullanıcı" görünür. */
	private int anonymizeDeactivatedUsers(Timestamp limit) {
		return this.jdbc.update("""
				update app_user set first_name = 'Silinmiş', last_name = 'kullanıcı',
				  email = 'deleted-' || id || '@invalid', password_hash = null, telegram_chat_id = null,
				  failed_login_count = 0, locked_until = null, status = 'ANONYMIZED'
				where status = 'DEACTIVATED' and deactivated_at < ?""", limit);
	}

	private static Timestamp before(Instant now, int days) {
		return Timestamp.from(now.minus(Duration.ofDays(days)));
	}

}
