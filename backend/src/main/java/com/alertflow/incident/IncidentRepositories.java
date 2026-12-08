package com.alertflow.incident;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface IncidentRepository extends JpaRepository<Incident, Long> {

	@Query("select i from Incident i where i.serviceId = :serviceId and i.fingerprint = :fingerprint and i.status <> com.alertflow.incident.IncidentStatus.RESOLVED")
	Optional<Incident> findOpen(long serviceId, String fingerprint);

	@Query(value = "select nextval('incident_number_seq')", nativeQuery = true)
	long nextNumber();

	/** BR-9: servisin açık olaylarının impact değerleri. */
	@Query("select i.impact from Incident i where i.serviceId = :serviceId and i.status <> com.alertflow.incident.IncidentStatus.RESOLVED and i.impact is not null")
	List<com.alertflow.admin.ServiceStatus> openImpacts(long serviceId);

	Optional<Incident> findByNumber(long number);

	/** FR-4.7.7: kapanışı eşikten eski, hatırlatması gitmemiş olaylar. Rapor durumu çağıranda süzülür. */
	@Query("select i from Incident i where i.status = com.alertflow.incident.IncidentStatus.RESOLVED and i.resolvedAt < :before and i.reportReminderSent = false and i.acknowledgedBy is not null")
	List<Incident> findReportReminderCandidates(Instant before);

	@Modifying
	@Query("update Incident i set i.reportReminderSent = true where i.id = :id")
	int markReportReminderSent(long id);

	/** Güncelleme ve kapatma aynı olay üzerinde sırayla çalışsın (4.5-A4). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Incident i where i.number = :number")
	Optional<Incident> lockByNumber(long number);

	/** Yükseltme adımı ile üstlenme sırayla çalışsın; aksi halde eski durum üstlenmenin üzerine yazılır. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Incident i where i.id = :id")
	Optional<Incident> lockById(long id);

	/** Üstlenme yarışı (FR-4.4.5, PRD 16): yalnızca TRIGGERED olay üstlenilir; etkilenen satır sayısı döner. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Incident i set i.status = com.alertflow.incident.IncidentStatus.ACKNOWLEDGED, i.acknowledgedAt = :at, i.acknowledgedBy = :userId where i.id = :id and i.status = com.alertflow.incident.IncidentStatus.TRIGGERED")
	int acknowledge(long id, long userId, Instant at);

	/** Durum sayfası (FR-4.9.4): servislerin impact'i olan açık olayları. */
	@Query("select i from Incident i where i.serviceId in :serviceIds and i.status <> com.alertflow.incident.IncidentStatus.RESOLVED and i.impact is not null order by i.openedAt desc")
	List<Incident> findOpenWithImpact(java.util.Collection<Long> serviceIds);

	/** Durum sayfası (FR-4.9.5): verilen andan sonra kapatılanlar. */
	@Query("select i from Incident i where i.serviceId in :serviceIds and i.status = com.alertflow.incident.IncidentStatus.RESOLVED and i.resolvedAt >= :since order by i.resolvedAt desc")
	List<Incident> findResolvedSince(java.util.Collection<Long> serviceIds, Instant since);

	/** Olay panosu: verilen durumlardaki olaylar, en yeni önce. */
	@Query("select i from Incident i where i.status in :statuses order by i.openedAt desc, i.id desc")
	Page<Incident> findByStatuses(List<IncidentStatus> statuses, Pageable pageable);

}

interface AlertRepository extends JpaRepository<Alert, Long> {

}

interface TimelineRepository extends JpaRepository<TimelineEntry, Long> {

	List<TimelineEntry> findByIncidentIdOrderByOccurredAtAscIdAsc(long incidentId);

	Optional<TimelineEntry> findFirstByIncidentIdAndPublicMessageIsNotNullOrderByIdDesc(long incidentId);

	/** Kamuya açık mesajlar, yeniden eskiye (FR-4.9.4). */
	List<TimelineEntry> findByIncidentIdInAndPublicMessageIsNotNullOrderByOccurredAtDescIdDesc(
			java.util.Collection<Long> incidentIds);

}

interface AckTokenRepository extends JpaRepository<AckToken, UUID> {

	/** FR-4.4.8: bu olay için yükseltme bildirimi almış mı (her bildirimde kişiye anahtar üretilir). */
	boolean existsByIncidentIdAndUserId(long incidentId, long userId);

}
