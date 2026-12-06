package com.se.lsrs.reservation.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.repository.UserRepository;

/**
 * US-10: 예약 한 건의 노쇼 처리.
 */
@Service
public class NoShowProcessor {

    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;

    public NoShowProcessor(
            ReservationRepository reservationRepository,
            UserRepository userRepository) {

        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
    }

    /**
     * 예약 1건 자동 취소 + 학생 노쇼 횟수 증가.
     * 두 작업은 하나의 트랜잭션으로 처리한다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean processOne(
            Long reservationId,
            LocalDateTime now,
            LocalDateTime cutoff,
            int threshold,
            int restrictionDays) {

        // 1. 조건부 UPDATE로 예약 자동 취소
        int updated = reservationRepository.autoCancelNoShow(
                reservationId, cutoff);

        // 이미 체크인 또는 취소된 예약은 노쇼 증가 X
        if (updated != 1) {
            return false;
        }

        // 2. 취소된 예약의 사용자 확인
        Reservation reservation = reservationRepository
                .findById(reservationId)
                .orElseThrow();

        Long userId = reservation.getUser().getUserId();

        // 3. 학생 행 잠금 (동시 노쇼 처리 방지)
        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow();

        // 4. 노쇼 횟수 증가 및 이용 제한 적용
        user.addNoShow(now, threshold, restrictionDays);

        return true;
    }
}
