package com.se.lsrs.dashboard.domain;

/**
 * 관리자 축소 그리드의 좌석 상태 (FR-A-02, US-12 AC2). 저장하지 않고 현재 시각의 진행 중 예약으로 계산한다.
 * 한 좌석에 해당 예약이 여럿이면 IN_USE &gt; WAITING 순으로 표시한다.
 */
public enum DashboardSeatStatus {
	/** 빈 좌석: 아래 둘에 해당하지 않음 */
	AVAILABLE,
	/** 사용 중: CHECKED_IN 예약이 현재 시각에 걸쳐 있음 */
	IN_USE,
	/** 체크인 대기: RESERVED 이고 시작 ≤ now ≤ 시작 + 체크인 가능 시간 (FR-X-01) */
	WAITING
}
