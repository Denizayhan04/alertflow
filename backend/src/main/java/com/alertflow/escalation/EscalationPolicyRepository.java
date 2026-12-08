package com.alertflow.escalation;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface EscalationPolicyRepository extends JpaRepository<EscalationPolicy, Long> {

	Optional<EscalationPolicy> findByServiceId(long serviceId);

	@Query("select distinct p from EscalationPolicy p join p.levels l join l.targetUserIds t where t = :userId")
	List<EscalationPolicy> findByTargetUser(long userId);

}
