package com.se.lsrs.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.se.lsrs.user.domain.PasswordResetToken;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.repository.PasswordResetTokenRepository;
import com.se.lsrs.user.repository.RefreshTokenRepository;
import com.se.lsrs.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class PasswordResetRefreshRevocationTest {

    @Mock UserRepository userRepository;
    @Mock PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordEncoder passwordEncoder;

    @Test
    void 비밀번호_재설정_성공시_모든_RefreshToken을_폐기한다() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T06:00:00Z"), ZoneId.of("Asia/Seoul"));
        LocalDateTime now = LocalDateTime.now(clock);
        User user = new User("20260001", "s1@univ.ac.kr", "old-hash", Role.STUDENT, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "userId", 1L);

        String rawToken = "raw-reset-token";
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        PasswordResetToken resetToken = new PasswordResetToken(user, hash, now.plusMinutes(30));
        given(passwordResetTokenRepository.findByTokenHashForUpdate(hash))
                .willReturn(Optional.of(resetToken));
        given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
        given(passwordEncoder.encode("NewPass123!")).willReturn("new-hash");

        PasswordResetService service = new PasswordResetService(userRepository,
                passwordResetTokenRepository, passwordEncoder, clock, refreshTokenRepository);
        service.resetPassword(rawToken, "NewPass123!");

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        assertThat(user.getTokenVersion()).isEqualTo(2);
        assertThat(resetToken.getUsedAt()).isEqualTo(now);
        verify(refreshTokenRepository).deleteByUserId(1L);
    }
}
