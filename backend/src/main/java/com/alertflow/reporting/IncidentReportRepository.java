package com.alertflow.reporting;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface IncidentReportRepository extends JpaRepository<IncidentReport, Long> {

	Optional<IncidentReport> findByIncidentId(long incidentId);

}
