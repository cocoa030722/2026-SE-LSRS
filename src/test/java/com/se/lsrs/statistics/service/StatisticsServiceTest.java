package com.se.lsrs.statistics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.policy.service.OperatingHours;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.repository.OccupiedInterval;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.seat.repository.SeatRepository;
import com.se.lsrs.statistics.dto.StatisticsResponse;
import com.se.lsrs.statistics.dto.StatisticsResponse.DailyUtilization;
import com.se.lsrs.statistics.dto.StatisticsResponse.HourlyUtilization;

/**
 * 좌석 사용 통계 (US-15) 단위 테스트.
 * 조건: 활성 좌석 2개, 운영 시간 09:00~19:00 (하루 10시간) → 하루 수용 = 2 × 10 × 60 = 1200분.
 */
@ExtendWith(MockitoExtension.class)
class StatisticsServiceTest {

	private static final LocalDate DAY1 = LocalDate.of(2026, 12, 1);

	private static final LocalDate DAY2 = LocalDate.of(2026, 12, 2);

	@Mock
	private ReservationRepository reservationRepository;

	@Mock
	private SeatRepository seatRepository;

	@Mock
	private PolicyService policyService;

	private StatisticsService statisticsService;

	@BeforeEach
	void setUp() {
		statisticsService = new StatisticsService(reservationRepository, seatRepository, policyService);
	}

	private void given2SeatsAnd9To19(List<OccupiedInterval> intervals, LocalDate from, LocalDate to) {
		given(policyService.operatingHours()).willReturn(new OperatingHours(9, 19));
		given(seatRepository.countByActiveTrue()).willReturn(2L);
		given(reservationRepository.findCheckedInIntervals(from.atStartOfDay(), to.plusDays(1).atStartOfDay()))
			.willReturn(intervals);
	}

	private static OccupiedInterval interval(LocalDate date, int startHour, int endHour) {
		return new OccupiedInterval(date.atTime(startHour, 0), date.atTime(endHour, 0));
	}

	@Test
	@DisplayName("AC1·3: 날짜별 가동률 = 체크인 예약 점유 분 ÷ (좌석 수 × 운영 시간)")
	void dailyUtilization() {
		// DAY1: 10~13시(180분) + 12~15시(180분) = 360분 → 360/1200 = 30.0%
		// DAY2: 9~10시(60분) → 5.0%
		given2SeatsAnd9To19(List.of(interval(DAY1, 10, 13), interval(DAY1, 12, 15), interval(DAY2, 9, 10)), DAY1,
				DAY2);

		StatisticsResponse result = statisticsService.getStatistics(DAY1, DAY2);

		assertThat(result.hasData()).isTrue();
		assertThat(result.activeSeatCount()).isEqualTo(2);
		assertThat(result.daily()).containsExactly(new DailyUtilization(DAY1, 360, 1200, 30.0),
				new DailyUtilization(DAY2, 60, 1200, 5.0));
	}

	@Test
	@DisplayName("AC2: 시간대별 가동률 = 그 시간대 점유 분 ÷ (좌석 수 × 60분 × 일수)")
	void hourlyUtilization() {
		given2SeatsAnd9To19(List.of(interval(DAY1, 10, 13), interval(DAY1, 12, 15)), DAY1, DAY1);

		StatisticsResponse result = statisticsService.getStatistics(DAY1, DAY1);

		assertThat(result.hourly()).hasSize(10);
		assertThat(result.hourly()).extracting(HourlyUtilization::hour).startsWith(9).endsWith(18);
		// 12시대: 두 예약이 모두 점유 → 120/120 = 100%
		assertThat(result.hourly().get(3)).isEqualTo(new HourlyUtilization(12, 120, 120, 100.0));
		// 10시대: 하나만 점유 → 50%, 9시대: 0%
		assertThat(result.hourly().get(1)).isEqualTo(new HourlyUtilization(10, 60, 120, 50.0));
		assertThat(result.hourly().get(0).utilizationRate()).isZero();
	}

	@Test
	@DisplayName("점유 구간 중 운영 시간 밖과 조회 기간 밖은 계산하지 않는다")
	void clipsOutsideOperatingHoursAndPeriod() {
		LocalDate dayBefore = DAY1.minusDays(1);
		// 7~10시 중 운영 시간 안 9~10시만(60분), 전날 예약은 기간 밖
		given2SeatsAnd9To19(List.of(interval(DAY1, 7, 10), interval(dayBefore, 18, 19)), DAY1, DAY1);

		StatisticsResponse result = statisticsService.getStatistics(DAY1, DAY1);

		assertThat(result.daily()).containsExactly(new DailyUtilization(DAY1, 60, 1200, 5.0));
	}

	@Test
	@DisplayName("AC4: 기간 안에 체크인된 예약이 없으면 hasData=false")
	void noData() {
		given2SeatsAnd9To19(List.of(), DAY1, DAY2);

		StatisticsResponse result = statisticsService.getStatistics(DAY1, DAY2);

		assertThat(result.hasData()).isFalse();
		assertThat(result.daily()).allSatisfy(day -> assertThat(day.utilizationRate()).isZero());
	}

	@Test
	@DisplayName("시작일이 종료일보다 늦으면 400")
	void rejectsInvertedPeriod() {
		assertThatThrownBy(() -> statisticsService.getStatistics(DAY2, DAY1))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATISTICS_PERIOD));
	}

	@Test
	@DisplayName("운영 종료 24:00 (다음 날 00:00) 까지의 예약도 그날 23시대로 계산한다")
	void handlesMidnightClose() {
		given(policyService.operatingHours()).willReturn(new OperatingHours(5, 24));
		given(seatRepository.countByActiveTrue()).willReturn(1L);
		given(reservationRepository.findCheckedInIntervals(DAY1.atStartOfDay(), DAY2.atStartOfDay()))
			.willReturn(List.of(new OccupiedInterval(DAY1.atTime(22, 0), LocalDateTime.of(DAY2, LocalTime.MIDNIGHT))));

		StatisticsResponse result = statisticsService.getStatistics(DAY1, DAY1);

		assertThat(result.daily().get(0).usedMinutes()).isEqualTo(120);
		assertThat(result.hourly()).last().isEqualTo(new HourlyUtilization(23, 60, 60, 100.0));
	}

	@Test
	@DisplayName("백분율은 소수 첫째 자리 반올림, 분모 0 이면 0")
	void rate() {
		assertThat(StatisticsService.rate(1, 3)).isEqualTo(33.3);
		assertThat(StatisticsService.rate(2, 3)).isEqualTo(66.7);
		assertThat(StatisticsService.rate(5, 0)).isZero();
	}

}
