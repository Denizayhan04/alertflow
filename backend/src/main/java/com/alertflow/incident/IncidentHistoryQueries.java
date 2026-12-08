package com.alertflow.incident;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alertflow.common.time.AppTime;

/**
 * Olay geçmişi sorguları (UC-6, FR-4.8.1-4). Filtreli liste ve özet tek SQL sorgusuyla; açılış zamanı aralığı
 * {@code ix_incident_opened_at} dizinini kullanır (PERF-7).
 */
@Service
public class IncidentHistoryQueries {

	private final JdbcTemplate jdbc;

	IncidentHistoryQueries(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** [from, to) açılış aralığı ve isteğe bağlı filtreler. */
	public record Filter(Instant from, Instant to, Long serviceId, Long teamId, Severity severity,
			IncidentStatus status) {
	}

	public record Row(long incidentId, long number, String displayNumber, String serviceName, Severity severity,
			IncidentStatus status, OffsetDateTime openedAt, Long acknowledgeSeconds, Long resolveSeconds) {
	}

	public record Page(List<Row> rows, long total) {
	}

	public record TeamAverage(String teamName, Double avgAcknowledgeSeconds, Double avgResolveSeconds) {
	}

	/** FR-4.8.4: toplam, yükseltilen olay sayısı (en az bir ESCALATED kaydı), ekip bazında ortalama MTTA/MTTR. */
	public record Summary(long total, long escalated, List<TeamAverage> teams) {
	}

	private record Where(String sql, List<Object> args) {
	}

	private static Where where(Filter f) {
		StringBuilder sql = new StringBuilder(" where i.opened_at >= ? and i.opened_at < ?");
		List<Object> args = new ArrayList<>(List.of(Timestamp.from(f.from()), Timestamp.from(f.to())));
		if (f.serviceId() != null) {
			sql.append(" and i.service_id = ?");
			args.add(f.serviceId());
		}
		if (f.teamId() != null) {
			sql.append(" and s.team_id = ?");
			args.add(f.teamId());
		}
		if (f.severity() != null) {
			sql.append(" and i.severity = ?");
			args.add(f.severity().name());
		}
		if (f.status() != null) {
			sql.append(" and i.status = ?");
			args.add(f.status().name());
		}
		return new Where(sql.toString(), args);
	}

	private static final String FROM = " from incident i join monitored_service s on s.id = i.service_id"
			+ " join team t on t.id = s.team_id";

	@Transactional(readOnly = true)
	public Page list(Filter filter, int page, int size) {
		Where w = where(filter);
		Long total = this.jdbc.queryForObject("select count(*)" + FROM + w.sql(), Long.class, w.args().toArray());
		List<Object> args = new ArrayList<>(w.args());
		args.add(size);
		args.add((long) page * size);
		List<Row> rows = this.jdbc.query("""
				select i.id, i.number, s.name, i.severity, i.status, i.opened_at,
				       extract(epoch from i.acknowledged_at - i.opened_at)::bigint as ack,
				       extract(epoch from i.resolved_at - i.opened_at)::bigint as res
				""" + FROM + w.sql() + " order by i.opened_at desc, i.id desc limit ? offset ?",
				(rs, n) -> new Row(rs.getLong(1), rs.getLong(2), "OLY-" + rs.getLong(2), rs.getString(3),
						Severity.valueOf(rs.getString(4)), IncidentStatus.valueOf(rs.getString(5)),
						AppTime.toApi(rs.getTimestamp(6).toInstant()), (Long) rs.getObject(7, Long.class),
						(Long) rs.getObject(8, Long.class)),
				args.toArray());
		return new Page(rows, total == null ? 0 : total);
	}

	@Transactional(readOnly = true)
	public Summary summary(Filter filter) {
		Where w = where(filter);
		List<Object[]> groups = this.jdbc.query("""
				select t.name, count(*),
				       count(*) filter (where exists (select 1 from timeline_entry e
				                                      where e.incident_id = i.id and e.type = 'ESCALATED')),
				       avg(extract(epoch from i.acknowledged_at - i.opened_at))::float8,
				       avg(extract(epoch from i.resolved_at - i.opened_at))::float8
				""" + FROM + w.sql() + " group by t.name order by t.name",
				(rs, n) -> new Object[] { rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getObject(4, Double.class),
						rs.getObject(5, Double.class) },
				w.args().toArray());
		long total = 0;
		long escalated = 0;
		List<TeamAverage> teams = new ArrayList<>();
		for (Object[] g : groups) {
			total += (Long) g[1];
			escalated += (Long) g[2];
			teams.add(new TeamAverage((String) g[0], (Double) g[3], (Double) g[4]));
		}
		return new Summary(total, escalated, teams);
	}

}
