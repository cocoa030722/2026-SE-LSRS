package com.se.lsrs.reservation.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.auth.CurrentUserProvider;
import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.dto.ReservationDetailResponse;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.reservation.security.QrTokenProvider;

@Service
@Transactional(readOnly = true)
public class ReservationDetailService {

    private final ReservationRepository reservationRepository;
    private final CurrentUserProvider currentUserProvider;
    private final QrTokenProvider qrTokenProvider;

    public ReservationDetailService(
            ReservationRepository reservationRepository,
            CurrentUserProvider currentUserProvider,
            QrTokenProvider qrTokenProvider) {

        this.reservationRepository = reservationRepository;
        this.currentUserProvider = currentUserProvider;
        this.qrTokenProvider = qrTokenProvider;
    }

    /**
     * US-09 AC1
     * 본인 예약 상세 정보와 QR 토큰 조회
     */
    public ReservationDetailResponse getReservationDetail(
            Long reservationId) {

        // 1. 현재 로그인한 사용자 ID 조회
        Long userId = currentUserProvider.currentUserId();

        // 2. 본인의 예약인지 확인하면서 조회
        Reservation reservation = reservationRepository
                .findByReservationIdAndUserUserId(
                        reservationId, userId)
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.RESERVATION_NOT_FOUND));

        // 3. 예약 상태가 RESERVED일 때만 QR 토큰 제공
        String qrToken = null;

        if (reservation.getStatus() == ReservationStatus.RESERVED) {
            qrToken = qrTokenProvider.generateToken(
                    reservation.getReservationId(),
                    reservation.getSeat().getSeatId()
            );
        }

        // 4. 예약 정보와 QR 토큰 반환
        return ReservationDetailResponse.from(
                reservation, qrToken);
    }
}
