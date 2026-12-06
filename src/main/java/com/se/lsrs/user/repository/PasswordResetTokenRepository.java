package com.se.lsrs.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.se.lsrs.user.domain.PasswordResetToken;

import jakarta.persistence.LockModeType;

public interface PasswordResetTokenRepository
        extends JpaRepository<PasswordResetToken, Long> {

    /**
     * 토큰을 잠금 상태로 조회한다.
     * 동일 토큰의 동시 사용을 방지하기 위함이다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
           select t
           from PasswordResetToken t
           where t.tokenHash = :tokenHash
           """)
    Optional<PasswordResetToken> findByTokenHashForUpdate(
            @Param("tokenHash") String tokenHash
    );
}
