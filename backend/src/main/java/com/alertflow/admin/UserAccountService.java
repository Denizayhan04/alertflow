package com.alertflow.admin;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kullanıcı hesaplarına diğer paketlerin (ör. {@code auth}) eriştiği public servis arayüzü (PRD 4.1).
 */
@Service
public class UserAccountService {

	private final UserRepository repository;

	private final Clock clock;

	public UserAccountService(UserRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public Optional<User> findByEmail(String email) {
		return this.repository.findByEmail(User.normalizeEmail(email));
	}

	@Transactional(readOnly = true)
	public Optional<User> findById(long id) {
		return this.repository.findById(id);
	}

	@Transactional(readOnly = true)
	public boolean hasAnyUser() {
		return this.repository.count() > 0;
	}

	/** Başarısız girişi kaydeder (FR-4.1.2). Hesap bu denemeyle kilitlendiyse true döner. */
	@Transactional
	public boolean recordFailedLogin(long userId, int maxFailures, Duration lockDuration) {
		User user = this.repository.findById(userId).orElseThrow();
		return user.registerFailedLogin(this.clock.instant(), maxFailures, lockDuration);
	}

	@Transactional
	public void recordSuccessfulLogin(long userId) {
		this.repository.findById(userId).orElseThrow().registerSuccessfulLogin();
	}

	/**
	 * İlk kurulumda ACTIVE bir Sistem Yöneticisi oluşturur (PRD 7.1). Parola özeti çağıran tarafından hesaplanır.
	 */
	@Transactional
	public User createInitialAdmin(String firstName, String lastName, String email, String passwordHash) {
		User user = new User(firstName, lastName, email, UserStatus.ACTIVE, Set.of(Role.SYSTEM_ADMIN),
				this.clock.instant());
		user.setPasswordHash(passwordHash);
		return this.repository.save(user);
	}

}
