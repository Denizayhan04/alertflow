package com.alertflow.admin;

import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kullanıcı hesaplarına diğer paketlerin eriştiği public servis arayüzü (PRD 4.1).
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
	public Map<Long, User> findByIds(Collection<Long> ids) {
		return this.repository.findByIdIn(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));
	}

	/** Rapor önlem sorumlusu seçimi (PRD 7.7): tüm aktif kullanıcılar, ada göre. */
	@Transactional(readOnly = true)
	public List<User> findActive() {
		return this.repository.findAllByOrderByFirstNameAscLastNameAsc().stream().filter(User::isActive).toList();
	}

	@Transactional(readOnly = true)
	public List<User> findActiveByRole(Role role) {
		return this.repository.findActiveByRole(role);
	}

	@Transactional(readOnly = true)
	public boolean hasAnyUser() {
		return this.repository.count() > 0;
	}

	/** FR-4.1.8: sohbet kimliğini hesaba kaydeder; aynı sohbet başka hesaba bağlıysa oradan kaldırılır. */
	@Transactional
	public void linkTelegram(long userId, long chatId) {
		this.repository.findByTelegramChatId(chatId)
			.stream()
			.filter(u -> !u.getId().equals(userId))
			.forEach(u -> u.setTelegramChatId(null));
		this.repository.findById(userId).orElseThrow().setTelegramChatId(chatId);
	}

	/** FR-4.1.9: panelden "Bağlantıyı Kaldır". Döner: bağlı mıydı. */
	@Transactional
	public boolean unlinkTelegram(long userId) {
		User user = this.repository.findById(userId).orElseThrow();
		boolean linked = user.getTelegramChatId() != null;
		user.setTelegramChatId(null);
		return linked;
	}

	/** FR-4.1.9: botta {@code /ayril}. Döner: bağlantısı kaldırılan kullanıcıların kimlikleri. */
	@Transactional
	public List<Long> unlinkTelegramChat(long chatId) {
		List<User> linked = this.repository.findByTelegramChatId(chatId);
		linked.forEach(u -> u.setTelegramChatId(null));
		return linked.stream().map(User::getId).toList();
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

	/** Etkinleştirme (FR-4.14.2, SEC-12): parola ve aydınlatma metni onayıyla hesap ACTIVE olur. */
	@Transactional
	public void activate(long userId, String passwordHash) {
		this.repository.findById(userId).orElseThrow().activate(passwordHash, this.clock.instant());
	}

	/** Parola sıfırlama ve değiştirme (FR-4.1.4, PRD 7.16). Parola özeti çağıran tarafından hesaplanır. */
	@Transactional
	public void changePassword(long userId, String passwordHash) {
		this.repository.findById(userId).orElseThrow().setPasswordHash(passwordHash);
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
