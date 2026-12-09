package com.se.lsrs.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AdminUserResponse;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.repository.RefreshTokenRepository;

/** 관리자 권한 부여·회수 (US-16) 단위 테스트 */
@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

	@Mock
	private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

	private AdminUserService adminUserService;

	@BeforeEach
	void setUp() {
		adminUserService = new AdminUserService(userRepository, refreshTokenRepository);
	}

	private static User user(String loginId, Role role, UserStatus status) {
		return new User(loginId, loginId + "@test.ac.kr", "hash", role, status);
	}

	@Test
	@DisplayName("AC1: 학생에게 관리자 권한을 주면 역할이 바뀌고 tokenVersion 이 올라 기존 토큰이 무효가 된다")
	void grantsAdmin() {
		User admin = user("admin1", Role.ADMIN, UserStatus.ACTIVE);
		User student = user("20260001", Role.STUDENT, UserStatus.ACTIVE);
		int versionBefore = student.getTokenVersion();
		given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE)).willReturn(List.of(admin));
		given(userRepository.findByIdForUpdate(2L)).willReturn(Optional.of(student));

		AdminUserResponse result = adminUserService.changeRole(2L, Role.ADMIN);

		assertThat(result.role()).isEqualTo(Role.ADMIN);
		assertThat(student.getTokenVersion()).isEqualTo(versionBefore + 1);
	}

    @Test
    @DisplayName("권한 변경 시 모든 Refresh Token을 폐기한다")
    void roleChangeRevokesRefreshTokens() {
        User admin = user("admin1", Role.ADMIN, UserStatus.ACTIVE);
        User student = user("20260001", Role.STUDENT, UserStatus.ACTIVE);
        org.springframework.test.util.ReflectionTestUtils.setField(student, "userId", 2L);
        given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE))
                .willReturn(List.of(admin));
        given(userRepository.findByIdForUpdate(2L)).willReturn(Optional.of(student));

        adminUserService.changeRole(2L, Role.ADMIN);

        verify(refreshTokenRepository).deleteByUserId(2L);
    }

	@Test
	@DisplayName("AC2: 관리자가 둘 이상이면 회수되고 tokenVersion 이 오른다")
	void revokesAdmin() {
		User admin1 = user("admin1", Role.ADMIN, UserStatus.ACTIVE);
		User admin2 = user("admin2", Role.ADMIN, UserStatus.ACTIVE);
		int versionBefore = admin2.getTokenVersion();
		given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE))
			.willReturn(List.of(admin1, admin2));
		given(userRepository.findByIdForUpdate(2L)).willReturn(Optional.of(admin2));

		AdminUserResponse result = adminUserService.changeRole(2L, Role.STUDENT);

		assertThat(result.role()).isEqualTo(Role.STUDENT);
		assertThat(admin2.getTokenVersion()).isEqualTo(versionBefore + 1);
	}

	@Test
	@DisplayName("AC3: 마지막 남은 관리자의 권한은 회수할 수 없다 (자기 자신 포함)")
	void rejectsRevokingLastAdmin() {
		User lastAdmin = user("admin1", Role.ADMIN, UserStatus.ACTIVE);
		int versionBefore = lastAdmin.getTokenVersion();
		given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE))
			.willReturn(List.of(lastAdmin));
		given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(lastAdmin));

		assertThatThrownBy(() -> adminUserService.changeRole(1L, Role.STUDENT))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LAST_ADMIN_REVOKE_NOT_ALLOWED));
		assertThat(lastAdmin.getRole()).isEqualTo(Role.ADMIN);
		assertThat(lastAdmin.getTokenVersion()).isEqualTo(versionBefore);
	}

	@Test
	@DisplayName("관리자 행 전체 → 대상 행 순서로 잠근다 (동시 회수 직렬화)")
	void locksAdminsBeforeTarget() {
		User admin1 = user("admin1", Role.ADMIN, UserStatus.ACTIVE);
		User admin2 = user("admin2", Role.ADMIN, UserStatus.ACTIVE);
		given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE))
			.willReturn(List.of(admin1, admin2));
		given(userRepository.findByIdForUpdate(2L)).willReturn(Optional.of(admin2));

		adminUserService.changeRole(2L, Role.STUDENT);

		InOrder order = inOrder(userRepository);
		order.verify(userRepository).findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE);
		order.verify(userRepository).findByIdForUpdate(2L);
	}

	@Test
	@DisplayName("같은 역할로 바꾸면 아무것도 바꾸지 않는다 (토큰 유지)")
	void sameRoleIsNoOp() {
		User student = user("20260001", Role.STUDENT, UserStatus.ACTIVE);
		int versionBefore = student.getTokenVersion();
		given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE)).willReturn(List.of());
		given(userRepository.findByIdForUpdate(2L)).willReturn(Optional.of(student));

		adminUserService.changeRole(2L, Role.STUDENT);

		assertThat(student.getTokenVersion()).isEqualTo(versionBefore);
	}

	@Test
	@DisplayName("없거나 탈퇴한 사용자는 404")
	void rejectsMissingOrWithdrawnUser() {
		given(userRepository.findAllByRoleAndStatusForUpdate(Role.ADMIN, UserStatus.ACTIVE)).willReturn(List.of());
		given(userRepository.findByIdForUpdate(9L)).willReturn(Optional.empty());
		given(userRepository.findByIdForUpdate(3L))
			.willReturn(Optional.of(user("WITHDRAWN_3", Role.STUDENT, UserStatus.WITHDRAWN)));

		assertThatThrownBy(() -> adminUserService.changeRole(9L, Role.ADMIN))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
		assertThatThrownBy(() -> adminUserService.changeRole(3L, Role.ADMIN))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
	}

	@Test
	@DisplayName("검색: 빈 학번 조건은 조건 없음으로 본다")
	void searchTreatsBlankAsNoCondition() {
		given(userRepository.searchNotWithdrawn(null, Role.ADMIN))
			.willReturn(List.of(user("admin1", Role.ADMIN, UserStatus.ACTIVE)));

		List<AdminUserResponse> result = adminUserService.search("  ", Role.ADMIN);

		assertThat(result).extracting(AdminUserResponse::loginId).containsExactly("admin1");
	}

}
