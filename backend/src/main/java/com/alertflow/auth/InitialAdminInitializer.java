package com.alertflow.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.alertflow.admin.UserAccountService;
import com.alertflow.common.config.AlertFlowProperties;
import com.alertflow.common.error.Messages;

/**
 * İlk kurulum: veritabanında hiç kullanıcı yoksa {@code INITIAL_ADMIN_EMAIL} ve {@code INITIAL_ADMIN_PASSWORD}
 * ile ACTIVE bir Sistem Yöneticisi oluşturur (PRD 7.1, D17). Parola politikası burada da geçerlidir.
 */
@Component
class InitialAdminInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(InitialAdminInitializer.class);

	private final UserAccountService users;

	private final PasswordEncoder passwordEncoder;

	private final AlertFlowProperties properties;

	private final Messages messages;

	private final Environment environment;

	InitialAdminInitializer(UserAccountService users, PasswordEncoder passwordEncoder, AlertFlowProperties properties,
			Messages messages, Environment environment) {
		this.environment = environment;
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.properties = properties;
		this.messages = messages;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (this.users.hasAnyUser()) {
			return;
		}
		AlertFlowProperties.InitialAdmin initial = this.properties.initialAdmin();
		if (initial == null || !StringUtils.hasText(initial.email()) || !StringUtils.hasText(initial.password())) {
			if (this.environment.matchesProfiles("prod")) {
				// İlk kurulumda yönetici olmadan panele kimse giremez; prod'da açılmayı reddet.
				throw new IllegalStateException(
						"Veritabanında kullanıcı yok: prod'da INITIAL_ADMIN_EMAIL ve INITIAL_ADMIN_PASSWORD zorunlu.");
			}
			log.warn("Veritabanında kullanıcı yok ve INITIAL_ADMIN_EMAIL / INITIAL_ADMIN_PASSWORD tanımlı değil. "
					+ "Panele giriş yapılamaz.");
			return;
		}
		if (!PasswordPolicy.isSatisfiedBy(initial.password())) {
			throw new IllegalStateException("INITIAL_ADMIN_PASSWORD parola politikasına uymuyor: "
					+ this.messages.get(PasswordPolicy.MESSAGE_KEY));
		}
		this.users.createInitialAdmin(this.messages.get("user.initialAdmin.firstName"),
				this.messages.get("user.initialAdmin.lastName"), initial.email(),
				this.passwordEncoder.encode(initial.password()));
		log.info("İlk Sistem Yöneticisi oluşturuldu.");
	}

}
