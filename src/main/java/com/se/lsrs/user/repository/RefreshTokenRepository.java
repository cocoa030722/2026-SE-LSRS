package com.se.lsrs.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.se.lsrs.user.domain.RefreshToken;

import jakarta.persistence.LockModeType;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** 락을 잡기 전 사용자 ID만 조회한다 (토큰 엔티티가 1차 캐시에 남는 문제 방지). */
    @Query("select t.user.userId from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(@Param("tokenHash") String tokenHash);

    /** 같은 토큰을 두 번 동시에 재발급하지 못하도록 토큰 행을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /** 비밀번호·권한 변경 또는 회원 탈퇴 시 발급된 모든 Refresh Token 폐기. */
    @Modifying(flushAutomatically = true)
    @Query("delete from RefreshToken t where t.user.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
