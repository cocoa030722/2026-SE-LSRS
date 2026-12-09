package com.se.lsrs.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.user.domain.RefreshToken;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AuthTokensResponse;
import com.se.lsrs.user.repository.RefreshTokenRepository;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.security.JwtProvider;

@ExtendWith(MockitoExtension.class)
class AuthSessionServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T06:00:00Z"), ZONE);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtProvider jwtProvider;

    private AuthSessionService service;

    @BeforeEach
    void setup() {
        service = new AuthSessionService(userRepository, refreshTokenRepository, passwordEncoder, jwtProvider, CLOCK);
    }

    private static User activeUser() {
        User user = new User("20260001", "s1@univ.ac.kr", "hash", Role.STUDENT, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "userId", 1L);
        return user;
    }

    private static String hash(String raw) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void 로그인_시_한시간_Access_및_7일_Refresh를_발급하고_해시만_저장한다() throws Exception {
        User user = activeUser();
        given(userRepository.findByLoginIdForUpdate("20260001")).willReturn(Optional.of(user));
        given(passwordEncoder.matches("Passw0rd!", "hash")).willReturn(true);
        given(jwtProvider.generateAccessToken(user)).willReturn("access-jwt");

        AuthTokensResponse result = service.login("20260001", "Passw0rd!");

        assertThat(result.accessToken()).isEqualTo("access-jwt");
        assertThat(result.refreshToken()).isNotBlank();
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash()).isEqualTo(hash(result.refreshToken()));
        assertThat(captor.getValue().getTokenHash()).isNotEqualTo(result.refreshToken());
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(NOW.plusDays(7));
        assertThat(captor.getValue().getTokenVersion()).isEqualTo(1);
    }

    @Test
    void 비밀번호가_틀리면_Refresh_발급하지_않는다() {
        User user = activeUser();
        given(userRepository.findByLoginIdForUpdate("20260001")).willReturn(Optional.of(user));
        // Mockito의 기본 boolean 반환값은 false.
        assertThatThrownBy(() -> service.login("20260001", "wrong"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void 재발급은_기존_Refresh를_폐기하고_새_쌍을_발급한다() throws Exception {
        User user = activeUser();
        RefreshToken oldToken = new RefreshToken(user, hash("old-refresh"), NOW.plusDays(1));
        given(refreshTokenRepository.findUserIdByTokenHash(hash("old-refresh")))
                .willReturn(Optional.of(1L));
        given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
        given(refreshTokenRepository.findByTokenHashForUpdate(hash("old-refresh")))
                .willReturn(Optional.of(oldToken));
        given(jwtProvider.generateAccessToken(user)).willReturn("new-access");

        AuthTokensResponse result = service.refresh("old-refresh");

        assertThat(oldToken.getRevokedAt()).isEqualTo(NOW);
        assertThat(result.accessToken()).isEqualTo("new-access");
        assertThat(result.refreshToken()).isNotEqualTo("old-refresh");
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void 이미_사용된_Refresh는_재발급을_거부한다() throws Exception {
        User user = activeUser();
        RefreshToken used = new RefreshToken(user, hash("used"), NOW.plusDays(1));
        used.revoke(NOW.minusMinutes(1));
        given(refreshTokenRepository.findUserIdByTokenHash(hash("used"))).willReturn(Optional.of(1L));
        given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
        given(refreshTokenRepository.findByTokenHashForUpdate(hash("used"))).willReturn(Optional.of(used));

        assertThatThrownBy(() -> service.refresh("used"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void 만료된_Refresh는_재발급을_거부한다() throws Exception {
        User user = activeUser();
        RefreshToken expired = new RefreshToken(user, hash("expired"), NOW.minusSeconds(1));
        given(refreshTokenRepository.findUserIdByTokenHash(hash("expired"))).willReturn(Optional.of(1L));
        given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
        given(refreshTokenRepository.findByTokenHashForUpdate(hash("expired"))).willReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.refresh("expired"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }

    @Test
    void 비밀번호_변경으로_tokenVersion이_달라진_Refresh는_무효다() throws Exception {
        User user = activeUser();
        RefreshToken old = new RefreshToken(user, hash("stale"), NOW.plusDays(1));
        user.changePassword("new-hash");
        given(refreshTokenRepository.findUserIdByTokenHash(hash("stale"))).willReturn(Optional.of(1L));
        given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
        given(refreshTokenRepository.findByTokenHashForUpdate(hash("stale"))).willReturn(Optional.of(old));

        assertThatThrownBy(() -> service.refresh("stale"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void 로그아웃은_서버의_Refresh를_폐기한다() throws Exception {
        User user = activeUser();
        RefreshToken token = new RefreshToken(user, hash("logout-token"), NOW.plusDays(1));
        given(refreshTokenRepository.findUserIdByTokenHash(hash("logout-token"))).willReturn(Optional.of(1L));
        given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
        given(refreshTokenRepository.findByTokenHashForUpdate(hash("logout-token")))
                .willReturn(Optional.of(token));

        service.logout("logout-token");

        assertThat(token.getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    void 없는_토큰을_로그아웃해도_오류가_없다() {
        org.assertj.core.api.Assertions.assertThatCode(() -> service.logout("unknown"))
                .doesNotThrowAnyException();
    }
}
