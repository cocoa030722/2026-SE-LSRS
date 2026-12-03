package com.se.lsrs.user.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;

/**
 * 학생 관리 화면의 학생 항목 (US-13 AC1). User 엔티티에 이름 필드가 없어 이름은 내려주지 않는다.
 *
 * @param loginId 학번
 * @param restrictedUntil 제한 해제 시각. 이미 지난 값이면 스케줄러 자동 해제 전이며 isRestricted 는 false 다
 * @param restricted 현재 이용 제한 중인지 (restrictedUntil &gt; now). JSON 이름은 isRestricted
 * @param reservations 진행 중 예약(RESERVED·CHECKED_IN, 종료 전), 시작 시각순. 강제 취소(US-14) 대상을 고른다
 */
public record AdminStudentResponse(Long studentId, String loginId, UserStatus status, int noShowCount,
		LocalDateTime restrictedUntil, @JsonProperty("isRestricted") boolean restricted,
		List<ActiveReservation> reservations) {

	public static AdminStudentResponse of(User user, LocalDateTime now, List<Reservation> activeReservations) {
		return new AdminStudentResponse(user.getUserId(), user.getLoginId(), user.getStatus(), user.getNoShowCount(),
				user.getRestrictedUntil(), user.isRestricted(now),
				activeReservations.stream().map(r -> ActiveReservation.of(r, user.getLoginId())).toList());
	}

	/** ForceCancelDialog(US-14)가 쓰는 예약 정보 { reservationId, seatNo, startAt, endAt, studentNo } */
	public record ActiveReservation(Long reservationId, String seatNo, LocalDateTime startAt, LocalDateTime endAt,
			ReservationStatus status, String studentNo) {

		static ActiveReservation of(Reservation reservation, String studentNo) {
			return new ActiveReservation(reservation.getReservationId(), reservation.getSeat().getSeatNo(),
					reservation.getStartAt(), reservation.getEndAt(), reservation.getStatus(), studentNo);
		}

	}

}
