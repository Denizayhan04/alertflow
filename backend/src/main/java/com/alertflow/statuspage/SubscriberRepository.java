package com.alertflow.statuspage;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface SubscriberRepository extends JpaRepository<Subscriber, Long> {

	Optional<Subscriber> findByEmail(String email);

	Optional<Subscriber> findByConfirmTokenHash(String hash);

	Optional<Subscriber> findByUnsubscribeTokenHash(String hash);

	/** FR-4.10.7: onaylı ve bu servisi (ya da tüm servisleri) seçmiş aboneler. */
	@Query("""
			select distinct s from Subscriber s left join s.serviceIds sid
			where s.confirmed = true and (s.allServices = true or sid = :serviceId)""")
	List<Subscriber> findRecipients(long serviceId);

	/** FR-4.10.3: 24 saatte onaylanmayan kayıtlar. */
	@Modifying
	@Query("delete from Subscriber s where s.confirmed = false and s.confirmExpiresAt < :now")
	int deleteExpiredUnconfirmed(Instant now);

}
