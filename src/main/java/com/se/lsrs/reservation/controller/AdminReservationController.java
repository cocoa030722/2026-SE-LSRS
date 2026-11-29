package com.se.lsrs.reservation.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.reservation.dto.AdminCancelRequest;
import com.se.lsrs.reservation.dto.AdminCancelResponse;
import com.se.lsrs.reservation.service.ReservationService;

import jakarta.validation.Valid;

/**
 * 관리자 예약 API (설계서 4장 PUT /api/admin/reservations/{id}/cancel, US-14).
 * /api/admin/** 의 관리자 권한 검사는 SecurityConfig(US-02)가 담당한다.
 */
@RestController
@RequestMapping("/api/admin/reservations")
public class AdminReservationController {

	private final ReservationService reservationService;

	public AdminReservationController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	/** 강제 취소 {reason, applyPenalty} (US-14 AC1~4) */
	@PutMapping("/{reservationId}/cancel")
	public AdminCancelResponse cancel(@PathVariable Long reservationId,
			@Valid @RequestBody AdminCancelRequest request) {
		return reservationService.cancelByAdmin(reservationId, request.reason(), request.applyPenalty());
	}

}
