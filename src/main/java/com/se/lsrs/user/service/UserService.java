package com.se.lsrs.user.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.repository.RefreshTokenRepository;

@Service
public class UserService {

    private static final List<ReservationStatus> IN_PROGRESS =
            List.of(ReservationStatus.RESERVED, ReservationStatus.CHECKED_IN);

    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;
    private final Clock clock;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;

    public UserService(UserRepository userRepository,
                       ReservationRepository reservationRepository,
                       Clock clock,
                       PasswordEncoder passwordEncoder,
                       RefreshTokenRepository refreshTokenRepository) {
        this.userRepository = userRepository;
        this.reservationRepository = reservationRepository;
        this.clock = clock;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenRepository = refreshTokenRepository;
    }


    /**
     * US-03 비밀번호 변경
     * 현재 비밀번호 검증 후 새 비밀번호를 암호화해 저장한다.
     * 변경 시 기존 JWT 토큰을 무효화한다.
     */
    @Transactional
    public void changePassword(String loginId,
                               String currentPassword,
                               String newPassword) {

        // 1. 입력값 확인
        if (loginId == null || loginId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }

        if (currentPassword == null || currentPassword.isBlank()
                || newPassword == null || newPassword.isBlank()) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT,
                    "현재 비밀번호와 새 비밀번호를 모두 입력해주세요.");
        }

        // 2. 로그인 사용자 조회
        Long userId = userRepository.findByLoginId(loginId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.UNAUTHENTICATED))
                .getUserId();

        // 3. 사용자 정보를 잠금 상태로 조회
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.UNAUTHENTICATED));

        // 4. 현재 비밀번호 확인
        if (!passwordEncoder.matches(
                currentPassword, user.getPasswordHash())) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT,
                    "현재 비밀번호가 올바르지 않습니다.");
        }

        // 5. 새 비밀번호 규칙 검증
        AuthService.validatePassword(newPassword);

        // 6. 새 비밀번호 암호화
        String encodedPassword = passwordEncoder.encode(newPassword);

        // 7. 비밀번호 변경 및 기존 JWT 무효화
        user.changePassword(encodedPassword);
        refreshTokenRepository.deleteByUserId(user.getUserId());
    }


    /**
     * 회원 탈퇴 (US-04). 진행 중 예약(RESERVED·CHECKED_IN)이 있거나 이용 제한(패널티) 중이면 거부한다 (AC2).
     * 같은 학생의 동시 예약과 겹치지 않도록 학생 행을 잠근 뒤 검사한다 (예약 생성과 같은 잠금 대상).
     */
    @Transactional
    public void withdraw(String loginId) {
        Long userId = userRepository.findByLoginId(loginId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED))
                .getUserId();
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));

        if (user.isRestricted(LocalDateTime.now(clock))
                || reservationRepository.existsByUserUserIdAndStatusIn(userId, IN_PROGRESS)) {
            throw new BusinessException(ErrorCode.WITHDRAW_NOT_ALLOWED);
        }

        user.withdraw();
        refreshTokenRepository.deleteByUserId(user.getUserId());
    }
}
