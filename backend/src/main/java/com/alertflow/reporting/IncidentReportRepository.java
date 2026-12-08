package com.alertflow.reporting;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface IncidentReportRepository extends JpaRepository<IncidentReport, Long> {

	Optional<IncidentReport> findByIncidentId(long incidentId);

	List<IncidentReport> findByIncidentIdIn(Collection<Long> incidentIds);

}
