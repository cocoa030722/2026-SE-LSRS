package com.se.lsrs.reservation.domain;

/**
 * 취소 사유 (Reservation.cancelReason).
 * 학생 직접 취소 사유: FR-X-02 / US-08 AC3. 관리자 강제 취소 사유: FR-X-21 / US-14 AC2.
 * '기타(OTHER)'는 두 경우에 함께 쓴다. 자동 취소(노쇼)는 사유를 남기지 않는다.
 */
public enum CancelReason {
	/** 일정 변경 (학생) */
	SCHEDULE_CHANGE(true, false),
	/** 좌석 위치 변경 (학생) */
	SEAT_CHANGE(true, false),
	/** 시간대 변경 (학생) */
	TIME_CHANGE(true, false),
	/** 시설 긴급 점검 (관리자) */
	FACILITY_INSPECTION(false, true),
	/** 이용 규정 위반 (관리자) */
	RULE_VIOLATION(false, true),
	/** 시스템 오류 보정 (관리자) */
	SYSTEM_CORRECTION(false, true),
	/** 기타 (학생·관리자 공통) */
	OTHER(true, true);

	private final boolean studentReason;

	private final boolean adminReason;

	CancelReason(boolean studentReason, boolean adminReason) {
		this.studentReason = studentReason;
		this.adminReason = adminReason;
	}

	/** 학생 직접 취소에서 고를 수 있는 사유인지 (FR-X-02) */
	public boolean isStudentReason() {
		return studentReason;
	}

	/** 관리자 강제 취소에서 고를 수 있는 사유인지 (FR-X-21) */
	public boolean isAdminReason() {
		return adminReason;
	}

}
