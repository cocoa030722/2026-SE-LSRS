package com.se.lsrs.reservation.dto;

import java.time.LocalDateTime;

import com.se.lsrs.reservation.domain.CancelReason;
import com.se.lsrs.reservation.domain.CanceledBy;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;

/**
 * 관리자 강제 취소 결과 (US-14). 처리 기록(사유·주체·패널티 여부)을 함께 돌려준다.
 *
 * @param studentNo 예약한 학생의 학번(loginId)
 */
public record AdminCancelResponse(Long reservationId, String studentNo, String seatNo, LocalDateTime startAt,
		LocalDateTime endAt, ReservationStatus status, CancelReason cancelReason, CanceledBy canceledBy,
		boolean penaltyApplied) {

	public static AdminCancelResponse from(Reservation reservation) {
		return new AdminCancelResponse(reservation.getReservationId(), reservation.getUser().getLoginId(),
				reservation.getSeat().getSeatNo(), reservation.getStartAt(), reservation.getEndAt(),
				reservation.getStatus(), reservation.getCancelReason(), reservation.getCanceledBy(),
				reservation.isPenaltyApplied());
	}

}
