package com.se.lsrs.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.user.domain.RefreshToken;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AuthTokensResponse;
import com.se.lsrs.user.repository.RefreshTokenRepository;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.security.JwtProvider;

/** US-02 C2: 로그인·Refresh 회전·서버 로그아웃. */
@Service
public class AuthSessionService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int REFRESH_DAYS = 7;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final Clock clock;

    public AuthSessionService(UserRepository userRepository,
                              RefreshTokenRepository refreshTokenRepository,
                              PasswordEncoder passwordEncoder,
                              JwtProvider jwtProvider,
                              Clock clock) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.clock = clock;
    }

    @Transactional
    public AuthTokensResponse login(String loginId, String rawPassword) {
        if (loginId == null || loginId.isBlank() || rawPassword == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 비밀번호 확인 및 토큰 발급 사이의 비밀번호 변경과 경합하지 않도록 사용자 행 잠금.
        User user = userRepository.findByLoginIdForUpdate(loginId)
                .orElseThrow(AuthSessionService::invalidCredentials);
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw invalidCredentials();
        }
        if (user.getStatus() == UserStatus.PENDING) {
            throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED,
                    "이메일 인증이 필요합니다. 인증을 완료한 뒤 로그인해 주세요.");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw invalidCredentials();
        }
        return issueTokens(user, LocalDateTime.now(clock));
    }

    /** Refresh Token을 단 한 번 사용해 Access/Refresh 쌍을 재발급한다 (rotation). */
    @Transactional
    public AuthTokensResponse refresh(String rawToken) {
        String tokenHash = tokenHash(rawToken);

        // 잠금 순서: 사용자 → RefreshToken. 비밀번호 변경/권한 변경의 폐기 순서와 일치시킨다.
        Long userId = refreshTokenRepository.findUserIdByTokenHash(tokenHash)
                .orElseThrow(AuthSessionService::invalidRefreshToken);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(AuthSessionService::invalidRefreshToken);
        RefreshToken locked = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(AuthSessionService::invalidRefreshToken);

        LocalDateTime now = LocalDateTime.now(clock);
        if (user.getStatus() != UserStatus.ACTIVE
                || !locked.isUsableAt(now)
                || locked.getTokenVersion() != user.getTokenVersion()
                || !locked.getUser().getUserId().equals(user.getUserId())) {
            throw invalidRefreshToken();
        }

        locked.revoke(now);
        return issueTokens(user, now);
    }

    /** 토큰이 없거나 이미 폐기되어도 204로 응답한다 (idempotent logout). */
    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 256) {
            return;
        }
        String hash = tokenHash(rawToken);
        Long userId = refreshTokenRepository.findUserIdByTokenHash(hash).orElse(null);
        if (userId == null) {
            return;
        }
        // 사용자 행 먼저 잠금: 재발급·사용자 변경과 잠금 순서 일치.
        if (userRepository.findByIdForUpdate(userId).isEmpty()) {
            return;
        }
        refreshTokenRepository.findByTokenHashForUpdate(hash)
                .ifPresent(token -> token.revoke(LocalDateTime.now(clock)));
    }

    private AuthTokensResponse issueTokens(User user, LocalDateTime now) {
        byte[] randomBytes = new byte[32];
        RANDOM.nextBytes(randomBytes);
        String rawRefresh = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        refreshTokenRepository.save(new RefreshToken(user, tokenHash(rawRefresh), now.plusDays(REFRESH_DAYS)));
        String accessToken = jwtProvider.generateAccessToken(user);
        return new AuthTokensResponse(accessToken, rawRefresh);
    }

    private static String tokenHash(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 256) {
            throw invalidRefreshToken();
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.UNAUTHENTICATED,
                "아이디 또는 비밀번호가 올바르지 않습니다.");
    }

    private static BusinessException invalidRefreshToken() {
        return new BusinessException(ErrorCode.UNAUTHENTICATED,
                "유효하지 않거나 만료된 Refresh Token입니다.");
    }
}
