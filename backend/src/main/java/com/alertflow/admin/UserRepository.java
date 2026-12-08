package com.alertflow.admin;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Yalnızca {@code admin} paketi içinden kullanılır; diğer paketler {@link UserAccountService}'i kullanır (PRD 4.1). */
interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);

}
