package com.alertflow.oncall;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.alertflow.oncall.OnCallCalculator.RotationSpec;
import com.alertflow.oncall.OnCallCalculator.Source;
import com.alertflow.oncall.OnCallCalculator.SwapSpec;

import static org.assertj.core.api.Assertions.assertThat;

class OnCallCalculatorTest {

	static final Predicate<Long> ALL_ACTIVE = id -> true;

	// Pazartesi 14.12.2026 09:00 İstanbul = 06:00Z; üyeler 1, 2, 3.
	static final RotationSpec ROTATION = new RotationSpec(Instant.parse("2026-12-01T00:00:00Z"), null,
			LocalDate.of(2026, 12, 14), LocalTime.of(9, 0), List.of(1L, 2L, 3L));

	private static Long onCall(String t, List<SwapSpec> swaps, Predicate<Long> active) {
		return OnCallCalculator.onCall(List.of(ROTATION), swaps, Instant.parse(t), active).userId();
	}

	@Test
	@DisplayName("BR-12 FR-4.11.1 haftalık devir İstanbul saatiyle devir gün ve saatinde yapılır, sıra döner")
	void weeklyHandover() {
		assertThat(onCall("2026-12-14T05:59:59Z", List.of(), ALL_ACTIVE)).isNull();
		assertThat(onCall("2026-12-14T06:00:00Z", List.of(), ALL_ACTIVE)).isEqualTo(1L);
		assertThat(onCall("2026-12-21T05:59:59Z", List.of(), ALL_ACTIVE)).isEqualTo(1L);
		assertThat(onCall("2026-12-21T06:00:00Z", List.of(), ALL_ACTIVE)).isEqualTo(2L);
		assertThat(onCall("2026-12-28T06:00:00Z", List.of(), ALL_ACTIVE)).isEqualTo(3L);
		assertThat(onCall("2027-01-04T06:00:00Z", List.of(), ALL_ACTIVE)).isEqualTo(1L);
	}

	@Test
	@DisplayName("FR-4.11.4 takas rotasyondan önceliklidir; yerine geçen pasifse rotasyona düşülür, rotasyondaki pasifse nöbetçi yok")
	void swapPrecedenceAndInactiveUsers() {
		List<SwapSpec> swaps = List.of(new SwapSpec(Instant.parse("2026-12-15T00:00:00Z"),
				Instant.parse("2026-12-16T00:00:00Z"), 9L));
		assertThat(onCall("2026-12-15T12:00:00Z", swaps, ALL_ACTIVE)).isEqualTo(9L);
		assertThat(onCall("2026-12-16T00:00:00Z", swaps, ALL_ACTIVE)).isEqualTo(1L);
		assertThat(onCall("2026-12-15T12:00:00Z", swaps, id -> id != 9L)).isEqualTo(1L);
		assertThat(onCall("2026-12-15T12:00:00Z", List.of(), id -> id != 1L)).isNull();
	}

	@Test
	@DisplayName("FR-4.11.5 FR-4.11.6 takvim dilimleri devir ve takas sınırlarında bölünür, boşluklar ayrıca döner")
	void segmentsAndGaps() {
		Instant from = Instant.parse("2026-12-14T00:00:00Z");
		Instant to = Instant.parse("2026-12-28T06:00:00Z");
		List<SwapSpec> swaps = List.of(new SwapSpec(Instant.parse("2026-12-15T00:00:00Z"),
				Instant.parse("2026-12-16T00:00:00Z"), 9L));
		Predicate<Long> active = id -> !Set.of(2L).contains(id);

		List<OnCallCalculator.Segment> segments = OnCallCalculator.segments(List.of(ROTATION), swaps, from, to, active);
		assertThat(segments).extracting(OnCallCalculator.Segment::userId).containsExactly(null, 1L, 9L, 1L, null);
		assertThat(segments.get(2).source()).isEqualTo(Source.SWAP);
		assertThat(segments.get(4).start()).isEqualTo(Instant.parse("2026-12-21T06:00:00Z"));

		List<OnCallCalculator.Segment> gaps = OnCallCalculator.gaps(List.of(ROTATION), swaps, from, to, active);
		assertThat(gaps).hasSize(2);
		assertThat(gaps.get(1).end()).isEqualTo(to);
	}

	@Test
	@DisplayName("FR-4.11.9 sürüm değişince yeni sürüm kendi başlangıcından itibaren geçerli olur")
	void versions() {
		Instant change = Instant.parse("2026-12-17T12:00:00Z");
		RotationSpec old = new RotationSpec(ROTATION.from(), change, ROTATION.startDate(), ROTATION.handoverTime(),
				ROTATION.members());
		RotationSpec current = new RotationSpec(change, null, ROTATION.startDate(), ROTATION.handoverTime(), List.of(5L));
		assertThat(OnCallCalculator.onCall(List.of(old, current), List.of(), Instant.parse("2026-12-17T11:59:59Z"), ALL_ACTIVE)
			.userId()).isEqualTo(1L);
		assertThat(OnCallCalculator.onCall(List.of(old, current), List.of(), change, ALL_ACTIVE).userId()).isEqualTo(5L);
	}

}
