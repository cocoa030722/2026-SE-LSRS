package com.se.lsrs.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.user.domain.PasswordResetToken;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.repository.PasswordResetTokenRepository;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.repository.RefreshTokenRepository;

@Service
public class PasswordResetService {

    private static final SecureRandom RANDOM = new SecureRandom();

    // 재설정 토큰 유효기간: 30분
    private static final int RESET_TOKEN_MINUTES = 30;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final RefreshTokenRepository refreshTokenRepository;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository resetTokenRepository,
            PasswordEncoder passwordEncoder,
            Clock clock,
            RefreshTokenRepository refreshTokenRepository) {

        this.userRepository = userRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    /**
     * 이메일 발송 계층에 전달할 정보.
     * 이 객체를 HTTP 응답으로 반환하면 안 된다.
     */
    public record ResetMail(String email, String token) {
    }

    /**
     * US-03 AC3, AC4
     * 비밀번호 재설정 토큰 발급
     */
    @Transactional
    public Optional<ResetMail> requestPasswordReset(String email) {

        if (email == null || email.isBlank()) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT,
                    "이메일을 입력해주세요.");
        }

        // 가입된 이메일인지 확인
        Optional<User> userOptional =
                userRepository.findByEmail(email.trim());

        // 없는 이메일이나 비활성 계정에는 토큰을 발급하지 않는다.
        if (userOptional.isEmpty()
                || userOptional.get().getStatus() != UserStatus.ACTIVE) {
            return Optional.empty();
        }

        User user = userOptional.get();

        // 안전한 랜덤 토큰 생성
        byte[] randomBytes = new byte[32];
        RANDOM.nextBytes(randomBytes);

        String rawToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        // 원본 토큰은 DB에 저장하지 않고 해시만 저장
        String tokenHash = hashToken(rawToken);

        LocalDateTime expiresAt =
                LocalDateTime.now(clock)
                        .plusMinutes(RESET_TOKEN_MINUTES);

        PasswordResetToken resetToken =
                new PasswordResetToken(
                        user,
                        tokenHash,
                        expiresAt
                );

        resetTokenRepository.save(resetToken);

        // 다음 단계에서 이메일을 발송할 때만 사용
        return Optional.of(new ResetMail(user.getEmail(), rawToken));
    }

    /**
     * US-03 AC3
     * 재설정 토큰 검증 후 새 비밀번호 저장
     */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {

        // 1. 입력값 검사
        if (rawToken == null || rawToken.isBlank()) {
            throw invalidToken();
        }

        if (newPassword == null || newPassword.isBlank()) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT,
                    "새 비밀번호를 입력해주세요.");
        }

        // 2. 기존 비밀번호 규칙 재사용
        AuthService.validatePassword(newPassword);

        // 3. 전달받은 토큰을 해시하여 DB 조회
        String tokenHash = hashToken(rawToken);

        PasswordResetToken resetToken =
                resetTokenRepository.findByTokenHashForUpdate(tokenHash)
                        .orElseThrow(PasswordResetService::invalidToken);

        LocalDateTime now = LocalDateTime.now(clock);

        // 4. 토큰 만료 및 재사용 여부 확인
        if (!resetToken.isUsableAt(now)) {
            throw invalidToken();
        }

        // 5. 사용자 조회 및 잠금
        Long userId = resetToken.getUser().getUserId();

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(PasswordResetService::invalidToken);

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw invalidToken();
        }

        // 6. 새 비밀번호 BCrypt 암호화
        String encodedPassword =
                passwordEncoder.encode(newPassword);

        // 7. 비밀번호 변경 및 기존 JWT 무효화
        user.changePassword(encodedPassword);
        refreshTokenRepository.deleteByUserId(user.getUserId());

        // 8. 토큰 사용 완료 처리
        resetToken.markUsed(now);
    }

    /**
     * 원본 토큰을 SHA-256 해시 문자열로 변환
     */
    private static String hashToken(String rawToken) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hashed = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hashed);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "SHA-256을 사용할 수 없습니다.", e);
        }
    }

    private static BusinessException invalidToken() {
        return new BusinessException(
                ErrorCode.INVALID_INPUT,
                "유효하지 않거나 만료된 재설정 링크입니다.");
    }
}
