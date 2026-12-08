package com.alertflow.incident;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface IncidentRepository extends JpaRepository<Incident, Long> {

	@Query("select i from Incident i where i.serviceId = :serviceId and i.fingerprint = :fingerprint and i.status <> com.alertflow.incident.IncidentStatus.RESOLVED")
	Optional<Incident> findOpen(long serviceId, String fingerprint);

	@Query(value = "select nextval('incident_number_seq')", nativeQuery = true)
	long nextNumber();

	/** BR-9: servisin açık olaylarının impact değerleri. */
	@Query("select i.impact from Incident i where i.serviceId = :serviceId and i.status <> com.alertflow.incident.IncidentStatus.RESOLVED and i.impact is not null")
	List<com.alertflow.admin.ServiceStatus> openImpacts(long serviceId);

}

interface AlertRepository extends JpaRepository<Alert, Long> {

}

interface TimelineRepository extends JpaRepository<TimelineEntry, Long> {

	List<TimelineEntry> findByIncidentIdOrderByOccurredAtAscIdAsc(long incidentId);

}

interface AckTokenRepository extends JpaRepository<AckToken, UUID> {

}
