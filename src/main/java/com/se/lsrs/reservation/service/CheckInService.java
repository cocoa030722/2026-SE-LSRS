package com.se.lsrs.reservation.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.policy.domain.PolicyKey;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.dto.CheckInResponse;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.reservation.security.QrTokenProvider;

@Service
public class CheckInService {

    private static final DateTimeFormatter CHECKIN_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReservationRepository reservationRepository;
    private final QrTokenProvider qrTokenProvider;
    private final PolicyService policyService;
    private final Clock clock;

    public CheckInService(
            ReservationRepository reservationRepository,
            QrTokenProvider qrTokenProvider,
            PolicyService policyService,
            Clock clock) {

        this.reservationRepository = reservationRepository;
        this.qrTokenProvider = qrTokenProvider;
        this.policyService = policyService;
        this.clock = clock;
    }

    /**
     * US-09: QR 토큰을 통한 체크인 처리
     */
    @Transactional
    public CheckInResponse checkIn(String qrToken) {

        // 1. QR 토큰 서명 검증
        QrTokenProvider.QrPayload payload =
                qrTokenProvider.verifyToken(qrToken)
                        .orElseThrow(() ->
                                new BusinessException(
                                        ErrorCode.CHECKIN_INVALID_QR));

        // 2. 예약 조회
        Reservation reservation = reservationRepository
                .findById(payload.reservationId())
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.CHECKIN_INVALID_QR));

        // 3. QR에 저장된 좌석 ID 확인
        if (!reservation.getSeat().getSeatId()
                .equals(payload.seatId())) {
            throw new BusinessException(
                    ErrorCode.CHECKIN_INVALID_QR);
        }

        // 4. 이미 체크인했거나 취소된 예약인지 확인
        if (reservation.getStatus() != ReservationStatus.RESERVED) {
            throw new BusinessException(
                    ErrorCode.CHECKIN_ALREADY_PROCESSED);
        }

        LocalDateTime now = LocalDateTime.now(clock);

        // 5. 체크인 가능 시간은 DB의 정책값 사용
        int windowMinutes = policyService.getInt(
                PolicyKey.CHECKIN_WINDOW_MIN);

        LocalDateTime startAt = reservation.getStartAt();
        LocalDateTime deadline = startAt.plusMinutes(windowMinutes);

        // 6. 시작 전 체크인 차단. 체크인 가능 시각을 안내한다 (AC3)
        if (now.isBefore(startAt)) {
            throw new BusinessException(
                    ErrorCode.CHECKIN_TOO_EARLY,
                    "예약 시작 전에는 체크인할 수 없습니다. 체크인 가능 시각: "
                            + startAt.format(CHECKIN_TIME_FORMAT)
                            + " ~ " + deadline.format(CHECKIN_TIME_FORMAT));
        }

        // 7. 체크인 마감 및 예약 종료 검사
        if (now.isAfter(deadline)
                || !now.isBefore(reservation.getEndAt())) {
            throw new BusinessException(
                    ErrorCode.CHECKIN_WINDOW_CLOSED);
        }

        // 8. 조건부 UPDATE로 중복 체크인 방지
        int updated = reservationRepository.checkIn(
                reservation.getReservationId(),
                now,
                now.minusMinutes(windowMinutes));

        if (updated != 1) {
            throw new BusinessException(
                    ErrorCode.CHECKIN_ALREADY_PROCESSED);
        }

        // 9. DB에서 변경된 예약 다시 조회
        Reservation checkedIn = reservationRepository
                .findById(reservation.getReservationId())
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.RESERVATION_NOT_FOUND));

        return CheckInResponse.from(checkedIn, now);
    }
}
