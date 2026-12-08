package com.alertflow.auth;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.stereotype.Component;

import com.alertflow.common.config.AlertFlowProperties;

/**
 * Giriş istek sınırı: IP başına dakikada 10 (IF-16, SEC-10). Tek sunucu olduğu için bellek içi.
 */
@Component
public class LoginRateLimiter {

	private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
		.expireAfterAccess(Duration.ofMinutes(10))
		.maximumSize(100_000)
		.build();

	private final int perMinute;

	LoginRateLimiter(AlertFlowProperties properties) {
		this.perMinute = properties.security().loginRateLimitPerMinute();
	}

	boolean tryAcquire(String ip) {
		String key = (ip == null) ? "unknown" : ip;
		return this.buckets.get(key, k -> Bucket.builder()
			.addLimit(Bandwidth.builder().capacity(this.perMinute).refillGreedy(this.perMinute, Duration.ofMinutes(1)).build())
			.build()).tryConsume(1);
	}

	/** Testler için: tüm sayaçları sıfırlar. */
	public void reset() {
		this.buckets.invalidateAll();
	}

}
