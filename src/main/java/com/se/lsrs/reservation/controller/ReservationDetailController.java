package com.se.lsrs.reservation.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.reservation.dto.ReservationDetailResponse;
import com.se.lsrs.reservation.service.ReservationDetailService;

/**
 * US-09 예약 상세 조회 및 QR 발급 API
 */
@RestController
@RequestMapping("/api/reservations")
public class ReservationDetailController {

    private final ReservationDetailService reservationDetailService;

    public ReservationDetailController(
            ReservationDetailService reservationDetailService) {

        this.reservationDetailService = reservationDetailService;
    }

    /**
     * GET /api/reservations/{reservationId}
     */
    @GetMapping("/{reservationId}")
    public ReservationDetailResponse getReservationDetail(
            @PathVariable Long reservationId) {

        return reservationDetailService
                .getReservationDetail(reservationId);
    }
}
