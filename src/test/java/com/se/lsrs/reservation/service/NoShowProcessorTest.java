package com.se.lsrs.reservation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class NoShowProcessorTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private UserRepository userRepository;

    private NoShowProcessor noShowProcessor;

    @BeforeEach
    void setUp() {
        noShowProcessor = new NoShowProcessor(
                reservationRepository,
                userRepository
        );
    }

    /**
     * 자동 취소 성공 시 노쇼 횟수 증가
     */
    @Test
    void 자동취소_성공시_노쇼횟수_증가() {

        // given
        Long reservationId = 10L;
        Long userId = 2L;

        LocalDateTime now =
                LocalDateTime.of(2026, 12, 7, 14, 20);

        LocalDateTime cutoff =
                now.minusMinutes(15);

        int threshold = 3;
        int restrictionDays = 7;

        Reservation reservation = mock(Reservation.class);
        User user = mock(User.class);

        // 예약 자동 취소 성공: UPDATE 결과 1
        when(reservationRepository.autoCancelNoShow(
                reservationId, cutoff
        )).thenReturn(1);

        when(reservationRepository.findById(
                reservationId
        )).thenReturn(Optional.of(reservation));

        when(reservation.getUser()).thenReturn(user);
        when(user.getUserId()).thenReturn(userId);

        when(userRepository.findByIdForUpdate(
                userId
        )).thenReturn(Optional.of(user));

        // when
        boolean result = noShowProcessor.processOne(
                reservationId,
                now,
                cutoff,
                threshold,
                restrictionDays
        );

        // then
        assertTrue(result);

        // 노쇼 횟수 증가 메서드가 1회 호출됐는지 확인
        verify(user, times(1)).addNoShow(
                now,
                threshold,
                restrictionDays
        );
    }

    /**
     * 이미 처리된 예약은 노쇼 중복 증가 방지
     */
    @Test
    void 자동취소_실패시_노쇼횟수_증가하지않음() {

        // given
        Long reservationId = 10L;

        LocalDateTime now =
                LocalDateTime.of(2026, 12, 7, 14, 20);

        LocalDateTime cutoff =
                now.minusMinutes(15);

        // 예약 상태 변경 실패: UPDATE 결과 0
        when(reservationRepository.autoCancelNoShow(
                reservationId, cutoff
        )).thenReturn(0);

        // when
        boolean result = noShowProcessor.processOne(
                reservationId,
                now,
                cutoff,
                3,
                7
        );

        // then
        assertFalse(result);

        // 사용자 조회 및 노쇼 증가는 실행되지 않아야 함
        verifyNoInteractions(userRepository);
    }
}
