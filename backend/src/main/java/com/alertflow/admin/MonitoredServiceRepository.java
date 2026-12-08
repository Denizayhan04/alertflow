package com.alertflow.admin;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MonitoredServiceRepository extends JpaRepository<MonitoredService, Long> {

	boolean existsByNameIgnoreCase(String name);

	boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

	List<MonitoredService> findAllByOrderByNameAsc();

	List<MonitoredService> findByTeamIdOrderByNameAsc(long teamId);

	long countByTeamId(long teamId);

	Optional<MonitoredService> findByKeyHashAndActiveTrue(String keyHash);

	/** FR-4.13.6: olayı olan servis silinemez. */
	@Query(value = "select exists(select 1 from incident where service_id = :serviceId)", nativeQuery = true)
	boolean hasIncidents(long serviceId);

}
