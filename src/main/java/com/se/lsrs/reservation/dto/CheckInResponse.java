package com.se.lsrs.reservation.dto;

import java.time.LocalDateTime;

import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;

public record CheckInResponse(
        Long reservationId,
        String seatNo,
        ReservationStatus status,
        LocalDateTime checkedInAt
) {
    public static CheckInResponse from(
            Reservation reservation,
            LocalDateTime checkedInAt) {

        return new CheckInResponse(
                reservation.getReservationId(),
                reservation.getSeat().getSeatNo(),
                reservation.getStatus(),
                checkedInAt
        );
    }
}
