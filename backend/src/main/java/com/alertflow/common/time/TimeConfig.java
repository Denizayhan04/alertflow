package com.alertflow.common.time;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Tüm zaman hesapları bu {@link Clock} ile yapılır (PRD 4.2). Testlerde sabit veya ilerletilebilir saat verilir.
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
