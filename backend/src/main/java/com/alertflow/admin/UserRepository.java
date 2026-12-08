package com.alertflow.admin;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Yalnızca {@code admin} paketi içinden kullanılır; diğer paketler {@link UserAccountService}'i kullanır (PRD 4.1). */
interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);

	boolean existsByEmailAndIdNot(String email, Long id);

	@Query("select u from User u join u.roles r where r = :role and u.status = com.alertflow.admin.UserStatus.ACTIVE order by u.firstName, u.lastName")
	List<User> findActiveByRole(Role role);

	List<User> findByIdIn(Collection<Long> ids);

	List<User> findByTelegramChatId(Long telegramChatId);

	List<User> findAllByOrderByFirstNameAscLastNameAsc();

}
