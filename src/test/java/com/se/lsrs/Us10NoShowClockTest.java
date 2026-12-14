package com.se.lsrs;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.reservation.service.NoShowService;

/**
 * US-10 AC4·5: 시간을 조작해 스케줄러가 하는 일(NoShowService.processNoShows)을 직접 실행한다.
 *  - 시작 후 14분: 예약 유지 / 15분 정각: 유지(15분 '초과'가 아님) / 16분: AUTO_CANCELLED, 노쇼 +1
 *  - 이미 AUTO_CANCELLED 된 뒤 다시 실행해도 노쇼 카운터는 늘지 않는다 (AC5)
 *
 * 예약별 처리는 별도 트랜잭션(REQUIRES_NEW)이라 롤백 테스트로는 확인할 수 없다. 데이터를 커밋하고 끝나면 지운다.
 * fixture-reservations.sql 의 예약 13번: 학생 2, 2026-12-03 09:00 시작, RESERVED.
 */
@SpringBootTest(properties = "app.noshow.scheduler.enabled=false")
@Import({ TestcontainersConfiguration.class, Us10NoShowClockTest.MutableClockConfig.class })
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Sql(scripts = { "/cleanup.sql", "/fixture-reservations.sql" },
		config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
@Sql(scripts = "/cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD,
		config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED))
class Us10NoShowClockTest {

	private static final ZoneId ZONE = ZoneId.systemDefault();

	/** 테스트가 시각을 옮길 수 있는 Clock */
	static class MutableClock extends Clock {

		private volatile Instant instant = Instant.now();

		void set(LocalDateTime time) {
			instant = time.atZone(ZONE).toInstant();
		}

		@Override
		public ZoneId getZone() {
			return ZONE;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return instant;
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class MutableClockConfig {

		@Bean
		@Primary
		MutableClock mutableClock() {
			return new MutableClock();
		}

	}

	@Autowired
	private MutableClock clock;

	@Autowired
	private NoShowService noShowService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private String status() {
		return jdbcTemplate.queryForObject("select status from reservation where reservation_id = 13", String.class);
	}

	private int noShowCount() {
		return jdbcTemplate.queryForObject("select no_show_count from users where user_id = 2", Integer.class);
	}

	@Test
	void 시작_후_14분에는_유지되고_15분을_넘긴_뒤_실행에서_자동_취소된다_AC4_AC5() {
		clock.set(LocalDateTime.of(2026, 12, 3, 9, 14));
		noShowService.processNoShows();
		assertThat(status()).isEqualTo("RESERVED");
		assertThat(noShowCount()).isZero();

		clock.set(LocalDateTime.of(2026, 12, 3, 9, 15));
		noShowService.processNoShows();
		assertThat(status()).isEqualTo("RESERVED");

		clock.set(LocalDateTime.of(2026, 12, 3, 9, 16));
		noShowService.processNoShows();
		assertThat(status()).isEqualTo("AUTO_CANCELLED");
		assertThat(noShowCount()).isOne();

		// AC5: 다음 실행에서 같은 예약을 다시 세지 않는다
		clock.set(LocalDateTime.of(2026, 12, 3, 9, 26));
		noShowService.processNoShows();
		assertThat(status()).isEqualTo("AUTO_CANCELLED");
		assertThat(noShowCount()).isOne();
	}

}
