package com.se.lsrs.reservation.repository;

import java.time.LocalDateTime;

import com.se.lsrs.reservation.domain.ReservationStatus;

/** 현재 시각에 걸친 진행 중 예약의 요약 (대시보드 좌석 상태 계산용, US-12) */
public record CurrentSeatReservation(Long seatId, ReservationStatus status, LocalDateTime startAt) {

}
