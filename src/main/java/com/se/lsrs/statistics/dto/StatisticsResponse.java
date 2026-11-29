package com.se.lsrs.statistics.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 좌석 사용 통계 (US-15). 가동률(%) = 사용 분 ÷ 수용 분 × 100, 소수 첫째 자리 반올림.
 *
 * @param operatingHours 계산에 쓴 운영 시간 (예: "05:00~24:00")
 * @param hasData 기간 안에 체크인된 예약이 있는지 (없으면 화면이 안내 문구를 표시, AC4)
 * @param daily 날짜별 가동률 (AC1)
 * @param hourly 시간대별 가동률. 기간 전체를 합산한다. 특정 날짜는 from = to 로 조회한다 (AC2)
 */
public record StatisticsResponse(LocalDate from, LocalDate to, long activeSeatCount, String operatingHours,
		boolean hasData, List<DailyUtilization> daily, List<HourlyUtilization> hourly) {

	/** 하루의 가동률 */
	public record DailyUtilization(LocalDate date, long usedMinutes, long capacityMinutes, double utilizationRate) {

	}

	/**
	 * 한 시간대 [hour:00, hour+1:00) 의 가동률
	 *
	 * @param hour 시작 시(0~23)
	 */
	public record HourlyUtilization(int hour, long usedMinutes, long capacityMinutes, double utilizationRate) {

	}

}
