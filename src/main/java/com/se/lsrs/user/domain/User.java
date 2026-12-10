package com.se.lsrs.user.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 회원 (설계서 3장 User).
 *
 * 노쇼·이용 제한 규칙 (설계서 3장 Business Rules):
 * - 노쇼 반영은 addNoShow()로만 한다. 스케줄러 자동 취소(US-10)와 패널티를 부여한 관리자 강제 취소(US-14 AC3)가 호출한다.
 * - 해제는 release()로만 한다(제한 해제 + 카운터 0). 스케줄러 자동 해제와 관리자 수동 해제(US-13 AC2)가 함께 쓴다.
 * - 노쇼 초기화(US-13 AC4)는 카운터만 0으로 만든다.
 */
@Entity
@Table(name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long userId;

	@Column(nullable = false, unique = true)
	private String loginId;

	@Column(nullable = false, unique = true)
	private String email;

	@Column(nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Role role;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private UserStatus status;

	@Column(nullable = false)
	private int noShowCount;

	/** NULL = 제한 없음 */
	private LocalDateTime restrictedUntil;

	@Column(nullable = false)
	private int tokenVersion;

	protected User() {
	}

	public User(String loginId, String email, String passwordHash, Role role, UserStatus status) {
        this.loginId = loginId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.status = status;
        this.noShowCount = 0;
        this.tokenVersion = 1;
    }

    public void activate() {
        this.status = UserStatus.ACTIVE;
    }

	/**
	 * US-03 비밀번호 변경
	 * 비밀번호 변경 시 기존 JWT를 무효화한다.
	 */
	public void changePassword(String newPasswordHash) {
		this.passwordHash = newPasswordHash;
		this.tokenVersion++;
	}

	public void withdraw() {
        this.status = UserStatus.WITHDRAWN;
        this.loginId = "WITHDRAWN_" + this.userId;
        this.email = "WITHDRAWN_" + this.userId + "@deleted.com";
        this.tokenVersion++;
    }

	/**
	 * 역할 변경 (US-16). tokenVersion 을 올려 기존 토큰을 무효화한다.
	 * 필터가 토큰 버전을 DB와 대조하므로 새 역할은 다음 로그인부터 반영된다 (설계서 3장, US-16 AC1·2).
	 */
	public void changeRole(Role newRole) {
		this.role = newRole;
		this.tokenVersion++;
	}

	/**
	 * 노쇼 반영 (FR-X-11·12, US-11 AC1·2). 카운터를 1 올리고, 기준 이상이면 now + restrictionDays 까지 이용을 제한한다.
	 * 이미 제한 중에 기준 이상이 되면 해제 시각을 now 기준으로 다시 정한다.
	 * 단, 관리자가 더 늦게 설정한 수동 제한(US-13 AC2)은 줄이지 않는다.
	 *
	 * @param threshold 노쇼 기준 횟수 (정책 NOSHOW_THRESHOLD)
	 * @param restrictionDays 제한 기간(일) (정책 RESTRICTION_DAYS)
	 */
	public void addNoShow(LocalDateTime now, int threshold, int restrictionDays) {
		// 제한 기간이 끝났는데 자동 해제 스케줄러가 아직 돌지 않았으면 먼저 해제한다(카운터 0, US-11 AC2).
		// 그래야 해제 후 첫 노쇼가 남아 있던 카운터 때문에 바로 다시 제한되지 않는다.
		releaseIfExpired(now);
		this.noShowCount++;
		if (this.noShowCount >= threshold) {
			LocalDateTime until = now.plusDays(restrictionDays);
			if (this.restrictedUntil == null || this.restrictedUntil.isBefore(until)) {
				this.restrictedUntil = until;
			}
		}
	}

	/** 이용 제한 해제 (US-11 AC2, US-13 AC2). 제한을 풀고 노쇼 카운터를 0으로 되돌린다. */
	public void release() {
		this.restrictedUntil = null;
		this.noShowCount = 0;
	}

	/**
	 * 제한 기간이 끝났으면 해제한다 (FR-X-12, US-11 AC2: 자동 해제 시 카운터 0).
	 * 자동 해제 스케줄러(RestrictionReleaseService)와 노쇼 반영(addNoShow)이 호출한다.
	 *
	 * @return 해제했으면 true
	 */
	public boolean releaseIfExpired(LocalDateTime now) {
		if (restrictedUntil == null || restrictedUntil.isAfter(now)) {
			return false;
		}
		release();
		return true;
	}

	/** 노쇼 이력 초기화 (US-13 AC4). 카운터만 0으로 만들고 이용 제한은 그대로 둔다. */
	public void resetNoShowCount() {
		this.noShowCount = 0;
	}

	/** 관리자 수동 이용 제한 (US-13 AC2). 해제 시각 검증(현재 이후)은 AdminStudentService 가 한다. */
	public void setManualRestriction(LocalDateTime until) {
		this.restrictedUntil = until;
	}

	public Long getUserId() {
		return userId;
	}

	public String getLoginId() {
		return loginId;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public Role getRole() {
		return role;
	}

	public UserStatus getStatus() {
		return status;
	}

	public int getNoShowCount() {
		return noShowCount;
	}

	public int getTokenVersion() {
		return tokenVersion;
	}

	public LocalDateTime getRestrictedUntil() {
		return restrictedUntil;
	}

	/** 이용 제한 중인지 (US-06 AC3). 해제 시각이 지났으면 release() 전이라도 제한하지 않는다. */
	public boolean isRestricted(LocalDateTime now) {
		return restrictedUntil != null && restrictedUntil.isAfter(now);
	}

}
