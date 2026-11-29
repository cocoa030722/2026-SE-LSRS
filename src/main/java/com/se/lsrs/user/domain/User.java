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
 * 회원 (설계서 3장 User). 이용 제한 판정 isRestricted()(US-06 AC3)만 둔다.
 * 생성(US-01)·노쇼 반영 addNoShow()/해제 release()(US-11) 등 동작은 각 담당이 추가한다.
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
