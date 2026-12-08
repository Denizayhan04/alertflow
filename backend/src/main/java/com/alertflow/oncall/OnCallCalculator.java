package com.alertflow.oncall;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Predicate;

import com.alertflow.common.time.AppTime;

/**
 * Nöbetçi hesabı (PRD 6.4, FR-4.3.1, FR-4.11.4, BR-12). Saf fonksiyonlar; veritabanına dokunmaz, böylece kaydetmeden
 * önceki önizleme ve boşluk tespiti aynı kodla yapılır.
 */
final class OnCallCalculator {

	enum Source {
		ROTATION, SWAP
	}

	/** {@code to} null ise geçerli sürüm. */
	record RotationSpec(Instant from, Instant to, LocalDate startDate, LocalTime handoverTime, List<Long> members) {

		boolean covers(Instant t) {
			return !t.isBefore(this.from) && (this.to == null || t.isBefore(this.to));
		}

		ZonedDateTime firstHandover() {
			return ZonedDateTime.of(this.startDate, this.handoverTime, AppTime.ZONE);
		}
	}

	record SwapSpec(Instant startsAt, Instant endsAt, Long replacementUserId) {

		boolean covers(Instant t) {
			return !t.isBefore(this.startsAt) && t.isBefore(this.endsAt);
		}
	}

	/** {@code userId} null ise nöbetçi yok. */
	record Assignment(Long userId, Source source) {

		static final Assignment NONE = new Assignment(null, null);
	}

	record Segment(Instant start, Instant end, Long userId, Source source) {
	}

	private OnCallCalculator() {
	}

	static Assignment onCall(List<RotationSpec> versions, List<SwapSpec> swaps, Instant t, Predicate<Long> isActive) {
		for (SwapSpec swap : swaps) {
			if (swap.covers(t) && swap.replacementUserId() != null && isActive.test(swap.replacementUserId())) {
				return new Assignment(swap.replacementUserId(), Source.SWAP);
			}
		}
		RotationSpec version = versions.stream().filter(v -> v.covers(t)).findFirst().orElse(null);
		if (version == null || version.members().isEmpty()) {
			return Assignment.NONE;
		}
		ZonedDateTime h0 = version.firstHandover();
		if (t.isBefore(h0.toInstant())) {
			return Assignment.NONE;
		}
		long k = ChronoUnit.WEEKS.between(h0, t.atZone(AppTime.ZONE));
		Long user = version.members().get((int) (k % version.members().size()));
		return (user != null && isActive.test(user)) ? new Assignment(user, Source.ROTATION) : Assignment.NONE;
	}

	/** [from, to) aralığını nöbetçi değiştiği noktalarda dilimler; aynı kişi ve kaynaktaki komşu dilimleri birleştirir. */
	static List<Segment> segments(List<RotationSpec> versions, List<SwapSpec> swaps, Instant from, Instant to,
			Predicate<Long> isActive) {
		TreeSet<Instant> bounds = new TreeSet<>(List.of(from, to));
		for (RotationSpec v : versions) {
			addIfInside(bounds, v.from(), from, to);
			addIfInside(bounds, v.to(), from, to);
			ZonedDateTime h0 = v.firstHandover();
			long k = Math.max(0, ChronoUnit.WEEKS.between(h0, from.atZone(AppTime.ZONE)));
			for (ZonedDateTime h = h0.plusWeeks(k); h.toInstant().isBefore(to); h = h.plusWeeks(1)) {
				addIfInside(bounds, h.toInstant(), from, to);
			}
		}
		for (SwapSpec s : swaps) {
			addIfInside(bounds, s.startsAt(), from, to);
			addIfInside(bounds, s.endsAt(), from, to);
		}
		List<Segment> result = new ArrayList<>();
		Instant previous = null;
		for (Instant bound : bounds) {
			if (previous != null) {
				Assignment a = onCall(versions, swaps, previous, isActive);
				Segment last = result.isEmpty() ? null : result.get(result.size() - 1);
				if (last != null && Objects.equals(last.userId(), a.userId()) && last.source() == a.source()) {
					result.set(result.size() - 1, new Segment(last.start(), bound, last.userId(), last.source()));
				}
				else {
					result.add(new Segment(previous, bound, a.userId(), a.source()));
				}
			}
			previous = bound;
		}
		return result;
	}

	/** Nöbetçisiz aralıklar (FR-4.11.6). */
	static List<Segment> gaps(List<RotationSpec> versions, List<SwapSpec> swaps, Instant from, Instant to,
			Predicate<Long> isActive) {
		return segments(versions, swaps, from, to, isActive).stream().filter(s -> s.userId() == null).toList();
	}

	private static void addIfInside(TreeSet<Instant> bounds, Instant t, Instant from, Instant to) {
		if (t != null && t.isAfter(from) && t.isBefore(to)) {
			bounds.add(t);
		}
	}

}
