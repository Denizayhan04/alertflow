package com.alertflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * AlertFlow uygulaması. Kimlik doğrulama {@code auth} paketindeki özel giriş akışıyla yapılır; Boot'un
 * bellek içi kullanıcı yapılandırması kapalıdır.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class AlertFlowApplication {

	public static void main(String[] args) {
		SpringApplication.run(AlertFlowApplication.class, args);
	}

}
