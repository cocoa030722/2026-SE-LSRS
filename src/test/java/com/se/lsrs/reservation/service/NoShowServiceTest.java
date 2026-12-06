package com.se.lsrs.reservation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.policy.domain.PolicyKey;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.repository.ReservationRepository;

@ExtendWith(MockitoExtension.class)
class NoShowServiceTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private NoShowProcessor noShowProcessor;

    @Mock
    private PolicyService policyService;

    private NoShowService noShowService;

    // 현재 시각: 2026-12-07 14:20
    private static final LocalDateTime NOW =
            LocalDateTime.of(2026, 12, 7, 14, 20);

    // 체크인 제한 시간 15분을 뺀 시각
    private static final LocalDateTime CUTOFF =
            NOW.minusMinutes(15);

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                Instant.parse("2026-12-07T05:20:00Z"),
                ZoneId.of("Asia/Seoul")
        );

        noShowService = new NoShowService(
                reservationRepository,
                noShowProcessor,
                policyService,
                clock
        );
    }

    /**
     * 테스트용 정책값 설정
     */
    private void setupPolicies() {
        when(policyService.getInt(
                PolicyKey.CHECKIN_WINDOW_MIN))
                .thenReturn(15);

        when(policyService.noShowThreshold())
                .thenReturn(3);

        when(policyService.restrictionDays())
                .thenReturn(7);
    }

    /**
     * US-10: 만료된 예약 여러 건 자동 취소
     */
    @Test
    void 여러_예약_자동취소_성공() {

        // given
        setupPolicies();

        when(reservationRepository.findExpiredReservedIds(CUTOFF))
                .thenReturn(List.of(101L, 102L, 103L));

        when(noShowProcessor.processOne(
                101L, NOW, CUTOFF, 3, 7))
                .thenReturn(true);

        when(noShowProcessor.processOne(
                102L, NOW, CUTOFF, 3, 7))
                .thenReturn(true);

        when(noShowProcessor.processOne(
                103L, NOW, CUTOFF, 3, 7))
                .thenReturn(true);

        // when
        int result = noShowService.processNoShows();

        // then
        assertEquals(3, result);

        verify(noShowProcessor, times(3))
                .processOne(
                        anyLong(),
                        eq(NOW),
                        eq(CUTOFF),
                        eq(3),
                        eq(7)
                );
    }

    /**
     * 이미 처리된 예약은 취소 건수에 포함하지 않음
     */
    @Test
    void 이미_처리된_예약은_건수에서_제외() {

        // given
        setupPolicies();

        when(reservationRepository.findExpiredReservedIds(CUTOFF))
                .thenReturn(List.of(101L, 102L));

        when(noShowProcessor.processOne(
                101L, NOW, CUTOFF, 3, 7))
                .thenReturn(true);

        when(noShowProcessor.processOne(
                102L, NOW, CUTOFF, 3, 7))
                .thenReturn(false);

        // when
        int result = noShowService.processNoShows();

        // then
        assertEquals(1, result);
    }

    /**
     * 한 예약 처리 중 예외가 발생해도
     * 다른 예약은 계속 처리
     */
    @Test
    void 일부_예약_실패해도_나머지_처리() {

        // given
        setupPolicies();

        when(reservationRepository.findExpiredReservedIds(CUTOFF))
                .thenReturn(List.of(101L, 102L, 103L));

        when(noShowProcessor.processOne(
                101L, NOW, CUTOFF, 3, 7))
                .thenReturn(true);

        when(noShowProcessor.processOne(
                102L, NOW, CUTOFF, 3, 7))
                .thenThrow(
                        new IllegalStateException("DB 처리 오류")
                );

        when(noShowProcessor.processOne(
                103L, NOW, CUTOFF, 3, 7))
                .thenReturn(true);

        // when
        int result = noShowService.processNoShows();

        // then
        assertEquals(2, result);

        // 세 번째 예약도 처리했는지 확인
        verify(noShowProcessor).processOne(
                103L, NOW, CUTOFF, 3, 7
        );
    }

    /**
     * 자동 취소 대상 예약이 없을 때
     */
    @Test
    void 만료된_예약이_없으면_처리하지_않음() {

        // given
        setupPolicies();

        when(reservationRepository.findExpiredReservedIds(CUTOFF))
                .thenReturn(List.of());

        // when
        int result = noShowService.processNoShows();

        // then
        assertEquals(0, result);

        // 체크인 마감 기준 시각 확인
        verify(reservationRepository)
                .findExpiredReservedIds(CUTOFF);

        // 취소 처리 호출이 없어야 함
        verifyNoInteractions(noShowProcessor);
    }
}
