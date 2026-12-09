package com.se.lsrs.reservation.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * US-09 QR 토큰 생성 및 검증.
 * 예약 ID와 좌석 ID를 HMAC-SHA256으로 서명한다.
 */
@Component
public class QrTokenProvider {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String VERSION = "v1";

    private final byte[] secretKey;

    public QrTokenProvider(
            @Value("${app.qr.secret}") String secret) {

        this.secretKey =
                secret.getBytes(StandardCharsets.UTF_8);

        if (secretKey.length < 32) {
            throw new IllegalArgumentException(
                    "QR 서명 키는 32바이트 이상이어야 합니다.");
        }
    }

    /**
     * 검증된 QR 토큰의 예약 정보
     */
    public record QrPayload(
            Long reservationId,
            Long seatId
    ) {
    }

    /**
     * 예약 ID와 좌석 ID로 QR 토큰 생성
     */
    public String generateToken(
            Long reservationId,
            Long seatId) {

        if (reservationId == null || seatId == null
                || reservationId <= 0 || seatId <= 0) {
            throw new IllegalArgumentException(
                    "예약 ID와 좌석 ID가 올바르지 않습니다.");
        }

        String payload = VERSION + ":"
                + reservationId + ":" + seatId;

        byte[] payloadBytes =
                payload.getBytes(StandardCharsets.UTF_8);

        String encodedPayload = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(payloadBytes);

        String signature = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(sign(payloadBytes));

        return encodedPayload + "." + signature;
    }

    /**
     * QR 토큰 서명 검증.
     * 변조되거나 형식이 잘못된 토큰이면 Optional.empty() 반환.
     */
    public Optional<QrPayload> verifyToken(String token) {

        if (token == null || token.isBlank()
                || token.length() > 512) {
            return Optional.empty();
        }

        try {
            String[] parts = token.split("\\.", -1);

            if (parts.length != 2) {
                return Optional.empty();
            }

            byte[] payloadBytes = Base64.getUrlDecoder()
                    .decode(parts[0]);

            byte[] providedSignature = Base64.getUrlDecoder()
                    .decode(parts[1]);

            byte[] expectedSignature = sign(payloadBytes);

            // 서명 비교 시 타이밍 공격을 방지한다.
            if (!MessageDigest.isEqual(
                    expectedSignature, providedSignature)) {
                return Optional.empty();
            }

            String payload = new String(
                    payloadBytes, StandardCharsets.UTF_8);

            String[] values = payload.split(":", -1);

            if (values.length != 3
                    || !VERSION.equals(values[0])) {
                return Optional.empty();
            }

            Long reservationId = Long.parseLong(values[1]);
            Long seatId = Long.parseLong(values[2]);

            if (reservationId <= 0 || seatId <= 0) {
                return Optional.empty();
            }

            return Optional.of(
                    new QrPayload(reservationId, seatId));

        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * HMAC-SHA256 서명 생성
     */
    private byte[] sign(byte[] payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);

            mac.init(new SecretKeySpec(
                    secretKey, ALGORITHM));

            return mac.doFinal(payload);

        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(
                    "QR 토큰 서명 처리에 실패했습니다.", e);
        }
    }
}
