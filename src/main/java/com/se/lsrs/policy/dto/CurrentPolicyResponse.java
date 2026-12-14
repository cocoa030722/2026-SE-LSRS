package com.se.lsrs.policy.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.se.lsrs.policy.service.AppliedPolicy;
import com.se.lsrs.policy.service.OperatingHours;

/**
 * GET /api/policies/current 응답: 적용 정책·시험 기간 여부 (US-07 AC3).
 * 운영 시간은 좌석 조회·예약 화면의 시간대 선택지(US-05·06)에 쓴다.
 *
 * @param openHour 운영 시작 시각(시)
 * @param closeHour 운영 종료 시각(시, 24 는 다음 날 00:00)
 * @param serverTime 서버의 현재 시각. 화면은 기본 시간대를 브라우저 시계가 아니라 이 값으로 정한다
 *                   (브라우저 시계가 틀리거나 시연용으로 서버 시각을 고정했을 때도 서버 판정과 맞는다)
 */
public record CurrentPolicyResponse(LocalDate targetDate, boolean examPeriod, LocalDate reservableFrom,
		LocalDate reservableUntil, int maxHours, int openHour, int closeHour, LocalDateTime serverTime) {

	public static CurrentPolicyResponse from(AppliedPolicy policy, OperatingHours hours, LocalDateTime serverTime) {
		return new CurrentPolicyResponse(policy.targetDate(), policy.examPeriod(), policy.reservableFrom(),
				policy.reservableUntil(), policy.maxHours(), hours.openHour(), hours.closeHour(), serverTime);
	}

}
