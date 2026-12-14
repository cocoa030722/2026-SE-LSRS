package com.se.lsrs.reservation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.policy.domain.PolicyKey;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.dto.CheckInResponse;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.reservation.security.QrTokenProvider;

@ExtendWith(MockitoExtension.class)
class CheckInServiceTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private QrTokenProvider qrTokenProvider;

    @Mock
    private PolicyService policyService;

    private CheckInService checkInService;

    // 테스트 시간을 2026-12-07 14:05로 고정
    private static final LocalDateTime NOW =
            LocalDateTime.of(2026, 12, 7, 14, 5);

    private static final String QR_TOKEN = "valid-test-token";

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                Instant.parse("2026-12-07T05:05:00Z"),
                ZoneId.of("Asia/Seoul")
        );

        checkInService = new CheckInService(
                reservationRepository,
                qrTokenProvider,
                policyService,
                clock
        );
    }

    /**
     * 정상적인 예약은 QR 체크인 성공
     */
    @Test
    void 정상_QR_체크인_성공() {

        Reservation reservation = mock(
                Reservation.class,
                RETURNS_DEEP_STUBS
        );

        Reservation checkedIn = mock(
                Reservation.class,
                RETURNS_DEEP_STUBS
        );

        // QR 토큰 검증 성공
        when(qrTokenProvider.verifyToken(QR_TOKEN))
                .thenReturn(Optional.of(
                        new QrTokenProvider.QrPayload(10L, 5L)
                ));

        // 예약 정보
        when(reservation.getSeat().getSeatId())
                .thenReturn(5L);

        when(reservation.getStatus())
                .thenReturn(ReservationStatus.RESERVED);

        // 시작 14:00, 현재 14:05
        when(reservation.getStartAt())
                .thenReturn(NOW.minusMinutes(5));

        when(reservation.getEndAt())
                .thenReturn(NOW.plusHours(1));

        when(reservation.getReservationId())
                .thenReturn(10L);

        // 체크인 허용 시간: 15분
        when(policyService.getInt(PolicyKey.CHECKIN_WINDOW_MIN))
                .thenReturn(15);

        // 첫 조회는 RESERVED, 두 번째 조회는 CHECKED_IN
        when(reservationRepository.findById(10L))
                .thenReturn(
                        Optional.of(reservation),
                        Optional.of(checkedIn)
                );

        // 조건부 UPDATE 성공
        when(reservationRepository.checkIn(
                10L,
                NOW,
                NOW.minusMinutes(15)
        )).thenReturn(1);

        when(checkedIn.getReservationId())
                .thenReturn(10L);

        when(checkedIn.getSeat().getSeatNo())
                .thenReturn("A-05");

        when(checkedIn.getStatus())
                .thenReturn(ReservationStatus.CHECKED_IN);

        // when
        CheckInResponse response =
                checkInService.checkIn(QR_TOKEN);

        // then
        assertEquals(10L, response.reservationId());

        assertEquals(
                ReservationStatus.CHECKED_IN,
                response.status()
        );

        assertEquals(NOW, response.checkedInAt());

        verify(reservationRepository).checkIn(
                10L,
                NOW,
                NOW.minusMinutes(15)
        );
    }

    /**
     * 예약 시작 전에는 체크인 불가
     */
    @Test
    void 예약_시작전_체크인_실패() {

        Reservation reservation = mock(
                Reservation.class,
                RETURNS_DEEP_STUBS
        );

        when(qrTokenProvider.verifyToken(QR_TOKEN))
                .thenReturn(Optional.of(
                        new QrTokenProvider.QrPayload(10L, 5L)
                ));

        when(reservationRepository.findById(10L))
                .thenReturn(Optional.of(reservation));

        when(reservation.getSeat().getSeatId())
                .thenReturn(5L);

        when(reservation.getStatus())
                .thenReturn(ReservationStatus.RESERVED);

        // 현재 14:05, 예약 시작 14:10
        when(reservation.getStartAt())
                .thenReturn(NOW.plusMinutes(5));

        when(policyService.getInt(PolicyKey.CHECKIN_WINDOW_MIN))
                .thenReturn(15);

        BusinessException e = assertThrows(
                BusinessException.class,
                () -> checkInService.checkIn(QR_TOKEN)
        );

        // AC3: 체크인 가능 시각(시작 ~ 시작+15분)을 안내한다
        assertEquals(
                "예약 시작 전에는 체크인할 수 없습니다. 체크인 가능 시각: 2026-12-07 14:10 ~ 2026-12-07 14:25",
                e.getMessage());

        verify(reservationRepository, never()).checkIn(
                anyLong(), any(), any()
        );
    }

    /**
     * 체크인 허용 시간 15분이 지나면 실패
     */
    @Test
    void 체크인_시간초과_실패() {

        Reservation reservation = mock(
                Reservation.class,
                RETURNS_DEEP_STUBS
        );

        when(qrTokenProvider.verifyToken(QR_TOKEN))
                .thenReturn(Optional.of(
                        new QrTokenProvider.QrPayload(10L, 5L)
                ));

        when(reservationRepository.findById(10L))
                .thenReturn(Optional.of(reservation));

        when(reservation.getSeat().getSeatId())
                .thenReturn(5L);

        when(reservation.getStatus())
                .thenReturn(ReservationStatus.RESERVED);

        // 시작 후 16분이 지났음
        when(reservation.getStartAt())
                .thenReturn(NOW.minusMinutes(16));

        when(reservation.getEndAt())
                .thenReturn(NOW.plusHours(1));

        when(policyService.getInt(PolicyKey.CHECKIN_WINDOW_MIN))
                .thenReturn(15);

        assertThrows(
                BusinessException.class,
                () -> checkInService.checkIn(QR_TOKEN)
        );

        verify(reservationRepository, never()).checkIn(
                anyLong(), any(), any()
        );
    }

    /**
     * 이미 체크인된 예약은 다시 체크인할 수 없음
     */
    @Test
    void 중복_체크인_실패() {

        Reservation reservation = mock(
                Reservation.class,
                RETURNS_DEEP_STUBS
        );

        when(qrTokenProvider.verifyToken(QR_TOKEN))
                .thenReturn(Optional.of(
                        new QrTokenProvider.QrPayload(10L, 5L)
                ));

        when(reservationRepository.findById(10L))
                .thenReturn(Optional.of(reservation));

        when(reservation.getSeat().getSeatId())
                .thenReturn(5L);

        when(reservation.getStatus())
                .thenReturn(ReservationStatus.CHECKED_IN);

        assertThrows(
                BusinessException.class,
                () -> checkInService.checkIn(QR_TOKEN)
        );

        verify(reservationRepository, never()).checkIn(
                anyLong(), any(), any()
        );
    }

    /**
     * 위조되거나 잘못된 QR 토큰은 거부
     */
    @Test
    void 잘못된_QR_체크인_실패() {

        when(qrTokenProvider.verifyToken("invalid-token"))
                .thenReturn(Optional.empty());

        assertThrows(
                BusinessException.class,
                () -> checkInService.checkIn("invalid-token")
        );

        // 유효하지 않은 QR은 DB 조회도 하지 않음
        verifyNoInteractions(reservationRepository);
    }
}
