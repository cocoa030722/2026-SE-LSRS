package com.se.lsrs.reservation.dto;

import java.time.LocalDateTime;

import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;

/**
 * US-09 예약 상세 조회 응답 DTO
 */
public record ReservationDetailResponse(
        Long reservationId,
        Long seatId,
        String seatNo,
        LocalDateTime startAt,
        LocalDateTime endAt,
        ReservationStatus status,
        LocalDateTime createdAt,
        String qrToken
) {

    public static ReservationDetailResponse from(
            Reservation reservation,
            String qrToken) {

        return new ReservationDetailResponse(
                reservation.getReservationId(),
                reservation.getSeat().getSeatId(),
                reservation.getSeat().getSeatNo(),
                reservation.getStartAt(),
                reservation.getEndAt(),
                reservation.getStatus(),
                reservation.getCreatedAt(),
                qrToken
        );
    }
}
