package com.se.lsrs.user.dto;

import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;

/**
 * 권한 관리 화면의 사용자 항목 (US-16).
 *
 * @param loginId 학번 또는 관리자 ID
 */
public record AdminUserResponse(Long userId, String loginId, Role role, UserStatus status) {

	public static AdminUserResponse from(User user) {
		return new AdminUserResponse(user.getUserId(), user.getLoginId(), user.getRole(), user.getStatus());
	}

}
