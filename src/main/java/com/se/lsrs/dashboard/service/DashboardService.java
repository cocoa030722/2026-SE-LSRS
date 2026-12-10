package com.se.lsrs.dashboard.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.dashboard.domain.DashboardSeatStatus;
import com.se.lsrs.dashboard.dto.DashboardResponse;
import com.se.lsrs.dashboard.dto.DashboardResponse.SeatCell;
import com.se.lsrs.dashboard.dto.DashboardResponse.Summary;
import com.se.lsrs.policy.domain.PolicyKey;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.repository.CurrentSeatReservation;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.seat.domain.Seat;
import com.se.lsrs.seat.repository.SeatRepository;

/**
 * 실시간 이용 현황 대시보드 (US-12, FR-A-01·02).
 *
 * 산식 (설계서 3장):
 * - 사용 중 = 현재 시각에 걸친 CHECKED_IN 예약의 좌석
 * - 체크인 대기 = RESERVED 이고 시작 ≤ now ≤ 시작 + CHECKIN_WINDOW_MIN (FR-X-01)
 * - 빈 좌석 = 그 외. 체크인 가능 시간이 지난 RESERVED 는 노쇼 자동 취소 대상이라 빈 좌석으로 본다.
 *   좌석 조회(US-05)·예약 생성(US-06)도 같은 기준으로 이 좌석을 가용으로 본다 (ReservationRepository 참고).
 * - 잔여 좌석 = 활성 좌석 − 사용 중 − 체크인 대기, 현재 가동률 = 사용 중 ÷ 활성 좌석 × 100
 *
 * 조회는 활성 좌석 1회 + 진행 중 예약 1회이고 좌석별 매핑은 메모리에서 한다 (N+1 없음).
 * 상태를 저장하지 않고 매번 계산하므로 체크인·취소·자동 취소가 다음 갱신에 바로 반영된다 (AC3).
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

	private final SeatRepository seatRepository;

	private final ReservationRepository reservationRepository;

	private final PolicyService policyService;

	private final Clock clock;

	public DashboardService(SeatRepository seatRepository, ReservationRepository reservationRepository,
			PolicyService policyService, Clock clock) {
		this.seatRepository = seatRepository;
		this.reservationRepository = reservationRepository;
		this.policyService = policyService;
		this.clock = clock;
	}

	public DashboardResponse getDashboard() {
		LocalDateTime now = LocalDateTime.now(clock);
		// 시작 시각이 이 시각 이후인 RESERVED 가 체크인 대기다 (now ≤ 시작 + 체크인 가능 시간)
		LocalDateTime waitingStartFrom = now.minusMinutes(policyService.getInt(PolicyKey.CHECKIN_WINDOW_MIN));

		List<Seat> seats = seatRepository.findAllByActiveTrueOrderByGridRowAscGridColAsc();
		Map<Long, DashboardSeatStatus> statusBySeat = new HashMap<>();
		for (CurrentSeatReservation reservation : reservationRepository.findInProgressAt(now)) {
			DashboardSeatStatus status = classify(reservation, waitingStartFrom);
			if (status != DashboardSeatStatus.AVAILABLE) {
				statusBySeat.merge(reservation.seatId(), status, DashboardService::higher);
			}
		}

		int inUse = 0;
		int waiting = 0;
		List<SeatCell> grid = new ArrayList<>(seats.size());
		for (Seat seat : seats) {
			DashboardSeatStatus status = statusBySeat.getOrDefault(seat.getSeatId(), DashboardSeatStatus.AVAILABLE);
			if (status == DashboardSeatStatus.IN_USE) {
				inUse++;
			}
			else if (status == DashboardSeatStatus.WAITING) {
				waiting++;
			}
			grid.add(new SeatCell(seat.getSeatId(), seat.getSeatNo(), seat.getZone(), seat.getGridRow(),
					seat.getGridCol(), status));
		}

		int total = seats.size();
		Summary summary = new Summary(total, inUse, total - inUse - waiting, waiting, utilizationRate(inUse, total));
		return new DashboardResponse(summary, grid);
	}

	private static DashboardSeatStatus classify(CurrentSeatReservation reservation, LocalDateTime waitingStartFrom) {
		if (reservation.status() == ReservationStatus.CHECKED_IN) {
			return DashboardSeatStatus.IN_USE;
		}
		if (reservation.status() == ReservationStatus.RESERVED && !reservation.startAt().isBefore(waitingStartFrom)) {
			return DashboardSeatStatus.WAITING;
		}
		return DashboardSeatStatus.AVAILABLE;
	}

	private static DashboardSeatStatus higher(DashboardSeatStatus a, DashboardSeatStatus b) {
		return (a == DashboardSeatStatus.IN_USE || b == DashboardSeatStatus.IN_USE) ? DashboardSeatStatus.IN_USE
				: DashboardSeatStatus.WAITING;
	}

	/** 이용 인원 ÷ 활성 좌석 × 100, 소수점 첫째 자리 반올림. 활성 좌석이 없으면 0 */
	static double utilizationRate(int inUse, int totalSeats) {
		if (totalSeats == 0) {
			return 0.0;
		}
		return Math.round(inUse * 1000.0 / totalSeats) / 10.0;
	}

}
