package com.se.lsrs.dashboard.dto;

import java.util.List;

import com.se.lsrs.dashboard.domain.DashboardSeatStatus;

/**
 * 실시간 이용 현황 대시보드 (GET /api/admin/dashboard, US-12).
 *
 * @param summary 현재 이용 인원·잔여 좌석·가동률 (AC1)
 * @param seatGrid 활성 좌석 전체, 그리드 순서 (AC2)
 */
public record DashboardResponse(Summary summary, List<SeatCell> seatGrid) {

	/**
	 * @param totalSeats 활성 좌석 수
	 * @param inUseSeats 현재 이용 인원 (CHECKED_IN)
	 * @param availableSeats 잔여 좌석 = 활성 좌석 − 사용 중 − 체크인 대기
	 * @param waitingSeats 체크인 대기 좌석 수
	 * @param utilizationRate 현재 가동률(%) = 이용 인원 ÷ 활성 좌석 × 100, 소수점 첫째 자리 (설계서 3장)
	 */
	public record Summary(int totalSeats, int inUseSeats, int availableSeats, int waitingSeats,
			double utilizationRate) {

	}

	public record SeatCell(Long seatId, String seatNo, String zone, int gridRow, int gridCol,
			DashboardSeatStatus status) {

	}

}
