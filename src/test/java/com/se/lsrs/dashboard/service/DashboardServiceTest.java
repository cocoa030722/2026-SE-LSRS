package com.se.lsrs.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.dashboard.domain.DashboardSeatStatus;
import com.se.lsrs.dashboard.dto.DashboardResponse;
import com.se.lsrs.dashboard.dto.DashboardResponse.SeatCell;
import com.se.lsrs.policy.domain.PolicyKey;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.repository.CurrentSeatReservation;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.seat.domain.Seat;
import com.se.lsrs.seat.repository.SeatRepository;

/** 실시간 이용 현황 대시보드 (US-12) 단위 테스트. 현재 시각은 2026-12-01 10:10 으로 고정한다. */
@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

	private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 10);

	private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

	@Mock
	private SeatRepository seatRepository;

	@Mock
	private ReservationRepository reservationRepository;

	@Mock
	private PolicyService policyService;

	private DashboardService dashboardService;

	@BeforeEach
	void setUp() {
		dashboardService = new DashboardService(seatRepository, reservationRepository, policyService, CLOCK);
		given(policyService.getInt(PolicyKey.CHECKIN_WINDOW_MIN)).willReturn(15);
	}

	private static Seat seat(long id, String seatNo, int row, int col) {
		Seat seat = mock(Seat.class);
		lenient().when(seat.getSeatId()).thenReturn(id);
		lenient().when(seat.getSeatNo()).thenReturn(seatNo);
		lenient().when(seat.getZone()).thenReturn("A");
		lenient().when(seat.getGridRow()).thenReturn(row);
		lenient().when(seat.getGridCol()).thenReturn(col);
		return seat;
	}

	private static CurrentSeatReservation at(long seatId, ReservationStatus status, LocalDateTime startAt) {
		return new CurrentSeatReservation(seatId, status, startAt);
	}

	@Test
	@DisplayName("AC1·2: 사용 중·체크인 대기·빈 좌석을 구분하고 이용 인원·잔여 좌석·가동률을 계산한다")
	void classifiesSeatsAndSummarizes() {
		List<Seat> seats = List.of(
				seat(1, "A-01", 1, 1), seat(2, "A-02", 1, 2), seat(3, "A-03", 1, 3), seat(4, "A-04", 2, 1));
		given(seatRepository.findAllByActiveTrueOrderByGridRowAscGridColAsc()).willReturn(seats);
		given(reservationRepository.findInProgressAt(NOW)).willReturn(List.of(
				// 1: 체크인함 → 사용 중
				at(1, ReservationStatus.CHECKED_IN, NOW.minusHours(1)),
				// 2: 10:00 시작, 10분 지남(15분 안) → 체크인 대기
				at(2, ReservationStatus.RESERVED, NOW.minusMinutes(10)),
				// 3: 09:00 시작, 체크인 가능 시간 지남 → 노쇼 자동 취소 대상이라 빈 좌석
				at(3, ReservationStatus.RESERVED, NOW.minusHours(1)),
				// 99: 비활성 좌석의 예약은 집계하지 않는다
				at(99, ReservationStatus.CHECKED_IN, NOW.minusHours(1))));

		DashboardResponse result = dashboardService.getDashboard();

		assertThat(result.seatGrid()).extracting(SeatCell::seatNo, SeatCell::status)
			.containsExactly(tuple("A-01", DashboardSeatStatus.IN_USE), tuple("A-02", DashboardSeatStatus.WAITING),
					tuple("A-03", DashboardSeatStatus.AVAILABLE), tuple("A-04", DashboardSeatStatus.AVAILABLE));
		assertThat(result.summary().totalSeats()).isEqualTo(4);
		assertThat(result.summary().inUseSeats()).isEqualTo(1);
		assertThat(result.summary().waitingSeats()).isEqualTo(1);
		assertThat(result.summary().availableSeats()).isEqualTo(2);
		// 1 ÷ 4 × 100
		assertThat(result.summary().utilizationRate()).isEqualTo(25.0);
	}

	@Test
	@DisplayName("AC2: 체크인 대기는 시작 ≤ now ≤ 시작+15분 (경계 포함)")
	void waitingBoundary() {
		List<Seat> seats = List.of(seat(1, "A-01", 1, 1), seat(2, "A-02", 1, 2), seat(3, "A-03", 1, 3));
		given(seatRepository.findAllByActiveTrueOrderByGridRowAscGridColAsc()).willReturn(seats);
		given(reservationRepository.findInProgressAt(NOW)).willReturn(List.of(
				at(1, ReservationStatus.RESERVED, NOW), // 방금 시작
				at(2, ReservationStatus.RESERVED, NOW.minusMinutes(15)), // 정확히 15분
				at(3, ReservationStatus.RESERVED, NOW.minusMinutes(15).minusSeconds(1)))); // 15분 1초

		DashboardResponse result = dashboardService.getDashboard();

		assertThat(result.seatGrid()).extracting(SeatCell::status)
			.containsExactly(DashboardSeatStatus.WAITING, DashboardSeatStatus.WAITING, DashboardSeatStatus.AVAILABLE);
		assertThat(result.summary().utilizationRate()).isZero();
	}

	@Test
	@DisplayName("가동률은 소수점 첫째 자리로 반올림한다 (설계서 3장 산식)")
	void roundsUtilizationRate() {
		List<Seat> seats = List.of(seat(1, "A-01", 1, 1), seat(2, "A-02", 1, 2), seat(3, "A-03", 1, 3));
		given(seatRepository.findAllByActiveTrueOrderByGridRowAscGridColAsc()).willReturn(seats);
		given(reservationRepository.findInProgressAt(NOW))
			.willReturn(List.of(at(1, ReservationStatus.CHECKED_IN, NOW.minusHours(1)),
					at(2, ReservationStatus.CHECKED_IN, NOW.minusHours(1))));

		DashboardResponse result = dashboardService.getDashboard();

		// 2 ÷ 3 × 100 = 66.66… → 66.7
		assertThat(result.summary().utilizationRate()).isEqualTo(66.7);
		assertThat(DashboardService.utilizationRate(1, 3)).isEqualTo(33.3);
		assertThat(DashboardService.utilizationRate(3, 3)).isEqualTo(100.0);
	}

	@Test
	@DisplayName("활성 좌석이 없으면 가동률 0 (0 으로 나누지 않는다)")
	void noSeats() {
		List<Seat> seats = List.of();
		given(seatRepository.findAllByActiveTrueOrderByGridRowAscGridColAsc()).willReturn(seats);
		given(reservationRepository.findInProgressAt(NOW)).willReturn(List.of());

		DashboardResponse result = dashboardService.getDashboard();

		assertThat(result.summary().totalSeats()).isZero();
		assertThat(result.summary().availableSeats()).isZero();
		assertThat(result.summary().utilizationRate()).isZero();
		assertThat(result.seatGrid()).isEmpty();
	}

	@Test
	@DisplayName("AC3: 상태를 저장하지 않으므로 체크인하면 다음 조회에서 체크인 대기 → 사용 중으로 바뀐다")
	void reflectsLatestReservations() {
		List<Seat> seats = List.of(seat(1, "A-01", 1, 1));
		given(seatRepository.findAllByActiveTrueOrderByGridRowAscGridColAsc()).willReturn(seats);
		given(reservationRepository.findInProgressAt(NOW)).willReturn(
				List.of(at(1, ReservationStatus.RESERVED, NOW.minusMinutes(5))),
				List.of(at(1, ReservationStatus.CHECKED_IN, NOW.minusMinutes(5))));

		assertThat(dashboardService.getDashboard().seatGrid().get(0).status()).isEqualTo(DashboardSeatStatus.WAITING);
		DashboardResponse after = dashboardService.getDashboard();
		assertThat(after.seatGrid().get(0).status()).isEqualTo(DashboardSeatStatus.IN_USE);
		assertThat(after.summary().utilizationRate()).isEqualTo(100.0);
	}

}
