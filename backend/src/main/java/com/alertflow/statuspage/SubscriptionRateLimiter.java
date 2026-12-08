package com.alertflow.statuspage;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.stereotype.Component;

/** Abonelik formu istek sınırı: IP başına saatte 5 (4.10-A5, IF-16). Tek sunucu olduğu için bellek içi. */
@Component
public class SubscriptionRateLimiter {

	private static final int PER_HOUR = 5;

	private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
		.expireAfterAccess(Duration.ofHours(2))
		.maximumSize(100_000)
		.build();

	boolean tryAcquire(String ip) {
		String key = (ip == null) ? "unknown" : ip;
		return this.buckets.get(key, k -> Bucket.builder()
			.addLimit(Bandwidth.builder().capacity(PER_HOUR).refillGreedy(PER_HOUR, Duration.ofHours(1)).build())
			.build()).tryConsume(1);
	}

	/** Testler için: tüm sayaçları sıfırlar. */
	public void reset() {
		this.buckets.invalidateAll();
	}

}
