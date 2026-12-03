package com.se.lsrs.policy.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * 정책 파라미터 키 (설계서 3장 PolicySetting). 값은 DB(policy_setting)에서 읽는다 (NFR 4.1).
 * 기본값은 data.sql 에 둔다. 다른 기능의 키는 각 담당이 추가한다.
 */
public enum PolicyKey {

	/** 평상시 예약 가능 기간: 오늘 ~ +N일 (FR-A-20) */
	NORMAL_DAYS(0),
	/** 평상시 최대 이용 시간(시간) (FR-A-20) */
	NORMAL_MAX_HOURS(1),
	/** 시험 기간 예약 가능 기간: 오늘 ~ +N일 (FR-A-20) */
	EXAM_DAYS(0),
	/** 시험 기간 최대 이용 시간(시간) (FR-A-20) */
	EXAM_MAX_HOURS(1),
	/** 체크인 가능 시간(분). 이 시간 안의 RESERVED('체크인 대기')까지 학생이 직접 취소할 수 있다 (FR-C-02, FR-X-01) */
	CHECKIN_WINDOW_MIN(1),
	/** 노쇼 기준 횟수. 노쇼 카운터가 이 값 이상이 되면 이용 제한 (FR-X-11, US-11 AC2) */
	NOSHOW_THRESHOLD(1),
	/** 이용 제한 기간(일). 제한 해제 시각 = 기준 도달 시각 + N일 (FR-X-12, US-11 AC2) */
	RESTRICTION_DAYS(1),
	/** 운영 시작 시각(시, 0~23). 예약은 이 시각 이후 정시부터 받는다 (설계서 3장, US-05·06) */
	OPEN_HOUR(0, 23),
	/** 운영 종료 시각(시, 1~24). 24 는 다음 날 00:00 이다 (설계서 3장, US-05·06) */
	CLOSE_HOUR(1, 24);

	private final int minValue;

	private final int maxValue;

	PolicyKey(int minValue) {
		this(minValue, Integer.MAX_VALUE);
	}

	PolicyKey(int minValue, int maxValue) {
		this.minValue = minValue;
		this.maxValue = maxValue;
	}

	public int minValue() {
		return minValue;
	}

	public int maxValue() {
		return maxValue;
	}

	public static Optional<PolicyKey> find(String name) {
		return Arrays.stream(values()).filter(key -> key.name().equals(name)).findFirst();
	}

}
