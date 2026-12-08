package com.alertflow.notification;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface NotificationRepository extends JpaRepository<Notification, Long> {

	/** Aynı (olay, kişi, kanal, amaç, kademe, deneme) varsa hiçbir şey yazmaz ve boş döner (FR-4.3.5, SEC-17). */
	@Query(value = "insert into notification (incident_id, user_id, channel, purpose, level, attempt, status, created_at) "
			+ "values (:incidentId, :userId, :channel, 'ESCALATION', :level, :attempt, 'PENDING', :now) "
			+ "on conflict do nothing returning id", nativeQuery = true)
	Optional<Long> insertEscalation(long incidentId, long userId, String channel, int level, int attempt, Instant now);

	/** Aynı kişiye aynı kademe ve denemede giden diğer kanal (4.3-A4). */
	@Query("select n from Notification n where n.incidentId = :incidentId and n.userId = :userId and n.purpose = 'ESCALATION' and n.level = :level and n.attempt = :attempt")
	List<Notification> findSiblings(long incidentId, long userId, int level, int attempt);

	/** Olay için gönderilmiş tüm yükseltme bildirimleri (FR-4.4.7). */
	@Query("select n from Notification n where n.incidentId = :incidentId and n.purpose = 'ESCALATION' order by n.id")
	List<Notification> findEscalations(long incidentId);

	/** Nöbet yükü (FR-4.8.5): aynı olay, kademe ve deneme kanal sayısından bağımsız bir kez; ilk gönderim zamanı. */
	@Query(value = "select user_id, min(sent_at) from notification where purpose = 'ESCALATION' and status = 'SENT' "
			+ "and sent_at >= :from and sent_at < :to group by incident_id, user_id, level, attempt", nativeQuery = true)
	java.util.List<Object[]> escalationDeliveries(java.time.Instant from, java.time.Instant to);

}
