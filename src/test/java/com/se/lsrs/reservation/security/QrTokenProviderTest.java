package com.se.lsrs.reservation.security;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QrTokenProviderTest {

    private QrTokenProvider qrTokenProvider;

    @BeforeEach
    void setUp() {
        // 테스트에서만 사용하는 QR 서명 키
        qrTokenProvider = new QrTokenProvider(
                "test-qr-secret-key-at-least-32-characters"
        );
    }

    /**
     * 정상 QR 토큰 생성 및 검증
     */
    @Test
    void 정상_QR_토큰_검증_성공() {

        // given: 예약 ID 10, 좌석 ID 5
        Long reservationId = 10L;
        Long seatId = 5L;

        // when: QR 토큰 생성 및 검증
        String token = qrTokenProvider.generateToken(
                reservationId, seatId
        );

        var result = qrTokenProvider.verifyToken(token);

        // then: 예약 및 좌석 정보가 정확한지 확인
        assertTrue(result.isPresent());
        assertEquals(10L, result.get().reservationId());
        assertEquals(5L, result.get().seatId());
    }

    /**
     * QR 토큰 내용이 변조되면 검증 실패
     */
    @Test
    void QR_토큰_변조시_검증_실패() {

        // given: 정상 QR 생성
        String token = qrTokenProvider.generateToken(
                10L, 5L
        );

        String[] parts = token.split("\\.");

        // 예약 ID를 10에서 99로 변조
        String changedPayload = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        "v1:99:5".getBytes(StandardCharsets.UTF_8)
                );

        String tamperedToken =
                changedPayload + "." + parts[1];

        // when: 변조된 QR 검증
        var result = qrTokenProvider.verifyToken(
                tamperedToken
        );

        // then: 검증 실패
        assertTrue(result.isEmpty());
    }

    /**
     * 잘못된 형식의 QR 토큰 검증 실패
     */
    @Test
    void 잘못된_QR_토큰_검증_실패() {

        // when
        var result = qrTokenProvider.verifyToken(
                "invalid-test-token"
        );

        // then
        assertTrue(result.isEmpty());
    }

    /**
     * 빈 QR 토큰 검증 실패
     */
    @Test
    void 빈_QR_토큰_검증_실패() {

        assertTrue(
                qrTokenProvider.verifyToken("").isEmpty()
        );

        assertTrue(
                qrTokenProvider.verifyToken(null).isEmpty()
        );
    }
}
