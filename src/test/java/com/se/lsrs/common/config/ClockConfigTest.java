package com.se.lsrs.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class ClockConfigTest {

	private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	@Test
	void 고정_시각을_주면_그날_그_시각에_멈춘다() {
		Clock clock = ClockConfig.create("14:05", LocalDate.of(2026, 12, 18), ZONE);

		assertThat(LocalDateTime.now(clock)).isEqualTo(LocalDateTime.of(2026, 12, 18, 14, 5));
		assertThat(LocalDateTime.now(clock)).isEqualTo(LocalDateTime.now(clock));
	}

	@Test
	void 비워_두면_실제_시계를_쓴다() {
		assertThat(ClockConfig.create("", LocalDate.of(2026, 12, 18), ZONE)).isEqualTo(Clock.system(ZONE));
		assertThat(ClockConfig.create(null, LocalDate.of(2026, 12, 18), ZONE)).isEqualTo(Clock.system(ZONE));
	}

}
