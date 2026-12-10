package com.se.lsrs.user.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long> {

	/**
	 * 학생 행을 비관적 잠금(SELECT … FOR UPDATE)으로 조회한다. 같은 학생의 동시 예약 요청을 직렬화한다
	 * (설계서 Core Flow 1, FR-R-11). 잠금 순서는 학생 → 좌석으로 고정한다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.userId = :userId")
	Optional<User> findByIdForUpdate(Long userId);

	/**
	 * 해당 역할·상태의 사용자 행을 모두 비관적 잠금으로 조회한다.
	 * 권한 회수가 동시에 들어와도 마지막 관리자가 남도록 직렬화한다 (US-16 AC3).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.role = :role and u.status = :status")
	List<User> findAllByRoleAndStatusForUpdate(Role role, UserStatus status);

	/** 탈퇴하지 않은 사용자 검색. 조건이 null 이면 그 조건은 무시한다 (US-16 권한 변경 대상 찾기). */
	@Query("""
			select u from User u
			where u.status <> com.se.lsrs.user.domain.UserStatus.WITHDRAWN
				and (:loginId is null or u.loginId = :loginId)
				and (:role is null or u.role = :role)
			order by u.loginId asc
			""")
	List<User> searchNotWithdrawn(String loginId, Role role);

	/** 제한 해제 시각이 지난 사용자 ID, ID순 (US-11 AC2 자동 해제 대상). 잠금은 사용자별로 따로 건다. */
	@Query("select u.userId from User u where u.restrictedUntil is not null and u.restrictedUntil <= :now order by u.userId")
	List<Long> findIdsWithExpiredRestriction(LocalDateTime now);

	/** 탈퇴하지 않은 학생 검색, 학번순. loginId 가 null 이면 전체 (US-13 AC1) */
	@Query("""
			select u from User u
			where u.role = com.se.lsrs.user.domain.Role.STUDENT
				and u.status <> com.se.lsrs.user.domain.UserStatus.WITHDRAWN
				and (:loginId is null or u.loginId = :loginId)
			order by u.loginId asc
			""")
	List<User> searchStudents(String loginId);

    Optional<User> findByLoginId(String loginId);

    /** 로그인/Refresh 발급 도중 비밀번호·권한 변경과 경합 방지. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.loginId = :loginId")
    Optional<User> findByLoginIdForUpdate(@org.springframework.data.repository.query.Param("loginId") String loginId);

	Optional<User> findByEmail(String email);

	boolean existsByLoginId(String loginId);

	boolean existsByEmail(String email);

}
