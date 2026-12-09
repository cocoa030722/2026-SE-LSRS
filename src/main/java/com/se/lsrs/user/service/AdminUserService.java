package com.se.lsrs.user.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AdminUserResponse;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.repository.RefreshTokenRepository;

/**
 * 관리자 권한 부여·회수 (US-16, FR-A-13).
 *
 * 규칙 (설계서 3장 Business Rules):
 * - 권한 변경 시 User.tokenVersion 을 올린다. 기존 토큰은 즉시 401 이 되고 새 역할은 다음 로그인부터 반영된다 (AC1·2).
 * - 마지막 남은 관리자의 권한은 회수할 수 없다 (AC3).
 */
@Service
@Transactional(readOnly = true)
public class AdminUserService {

	private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

	public AdminUserService(UserRepository userRepository,
                             RefreshTokenRepository refreshTokenRepository) {
		this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
	}

	/** 권한 변경 대상 찾기. 탈퇴 계정은 제외한다. 빈 문자열 조건은 조건 없음으로 본다. */
	public List<AdminUserResponse> search(String loginId, Role role) {
		String loginIdCondition = (loginId == null || loginId.isBlank()) ? null : loginId.trim();
		return userRepository.searchNotWithdrawn(loginIdCondition, role)
			.stream()
			.map(AdminUserResponse::from)
			.toList();
	}

	/**
	 * 권한 부여(role=ADMIN)·회수(role=STUDENT).
	 *
	 * 순서: 활성 관리자 행 전체 → 대상 행을 잠근 뒤 검사한다. 관리자 둘이 서로의 권한을 동시에 회수해도
	 * 한쪽만 반영되어 관리자가 0명이 되지 않는다 (AC3). 잠금 순서는 항상 같아 교착이 생기지 않는다.
	 * 격리 수준 READ COMMITTED: 잠금 대상이 아닌 행까지 잠그지 않게 한다 (예약 생성과 같은 기준).
	 * 이미 같은 역할이면 아무것도 바꾸지 않는다(토큰도 유지).
	 *
	 * @throws BusinessException USER_NOT_FOUND(404, 없거나 탈퇴한 사용자),
	 * LAST_ADMIN_REVOKE_NOT_ALLOWED(409)
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public AdminUserResponse changeRole(Long userId, Role newRole) {
		List<User> activeAdmins = userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE);
		User target = userRepository.findByIdForUpdate(userId)
			.filter(user -> user.getStatus() != UserStatus.WITHDRAWN)
			.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

		if (target.getRole() == newRole) {
			return AdminUserResponse.from(target);
		}

		boolean revokingActiveAdmin = target.getRole() == Role.ADMIN && target.getStatus() == UserStatus.ACTIVE;
		if (revokingActiveAdmin && activeAdmins.size() <= 1) {
			throw new BusinessException(ErrorCode.LAST_ADMIN_REVOKE_NOT_ALLOWED);
		}

		target.changeRole(newRole);
        refreshTokenRepository.deleteByUserId(target.getUserId());
		return AdminUserResponse.from(target);
	}

}
