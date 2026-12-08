package com.alertflow.support;

import java.time.Instant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class TestSupportConfiguration {

	public static final Instant START = Instant.parse("2026-12-21T00:00:00Z");

	@Bean
	@Primary
	MutableClock testClock() {
		return new MutableClock(START);
	}

	@Bean
	@Primary
	CapturingMailSender capturingMailSender() {
		return new CapturingMailSender();
	}

	@Bean
	@Primary
	FakeTelegram fakeTelegram() {
		return new FakeTelegram();
	}

	@Bean
	TestData testData(org.springframework.jdbc.core.JdbcTemplate jdbc,
			org.springframework.security.crypto.password.PasswordEncoder encoder, MutableClock clock,
			CapturingMailSender mail, org.quartz.Scheduler scheduler, FakeTelegram telegram,
			com.alertflow.auth.LoginRateLimiter rateLimiter,
			com.alertflow.statuspage.SubscriptionRateLimiter subscriptionRateLimiter) {
		return new TestData(jdbc, encoder, clock, mail, scheduler, telegram, rateLimiter, subscriptionRateLimiter);
	}

}
