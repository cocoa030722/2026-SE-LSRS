package com.se.lsrs.reservation.repository;

import java.time.LocalDateTime;

/** 체크인된 예약 1건의 점유 구간 [startAt, endAt) (가동률 계산용, US-15) */
public record OccupiedInterval(LocalDateTime startAt, LocalDateTime endAt) {

}
