package com.alertflow.notification;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface NotificationRepository extends JpaRepository<Notification, Long> {

	/** Aynı (olay, kişi, kanal, amaç, kademe, deneme) varsa hiçbir şey yazmaz ve boş döner (FR-4.3.5, SEC-17). */
	@Query(value = """
			insert into notification (incident_id, user_id, channel, purpose, level, attempt, status, created_at)
			values (:incidentId, :userId, :channel, 'ESCALATION', :level, :attempt, 'PENDING', :now)
			on conflict do nothing returning id""", nativeQuery = true)
	Optional<Long> insertEscalation(long incidentId, long userId, String channel, int level, int attempt, Instant now);

}
