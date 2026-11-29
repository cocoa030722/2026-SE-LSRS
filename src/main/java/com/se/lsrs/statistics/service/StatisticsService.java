package com.se.lsrs.statistics.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.policy.service.OperatingHours;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.repository.OccupiedInterval;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.seat.repository.SeatRepository;
import com.se.lsrs.statistics.dto.StatisticsResponse;
import com.se.lsrs.statistics.dto.StatisticsResponse.DailyUtilization;
import com.se.lsrs.statistics.dto.StatisticsResponse.HourlyUtilization;

/**
 * 좌석 사용 통계 (US-15, FR-A-03).
 *
 * 가동률 (설계서 3장 Business Rules) = CHECKED_IN 예약의 점유 시간(startAt~endAt) 합 ÷ (활성 좌석 수 × 운영 시간).
 * - 날짜별: 분모 = 활성 좌석 수 × 하루 운영 시간 (AC1)
 * - 시간대별: 분모 = 활성 좌석 수 × 1시간 × 조회 일수 (AC2)
 * - 점유 구간은 운영 시간과 조회 기간 밖을 잘라 낸다. 수치는 체크인된 예약 데이터로만 계산한다 (AC3).
 *
 * 한계: 활성 좌석 수와 운영 시간은 조회 시점의 값을 쓴다 (과거 이력은 저장하지 않음).
 * CHECKED_IN 예약은 QR 체크인(US-09)이 만든다. US-09 전에는 시드·테스트 데이터로만 수치가 생긴다.
 */
@Service
@Transactional(readOnly = true)
public class StatisticsService {

	private final ReservationRepository reservationRepository;

	private final SeatRepository seatRepository;

	private final PolicyService policyService;

	public StatisticsService(ReservationRepository reservationRepository, SeatRepository seatRepository,
			PolicyService policyService) {
		this.reservationRepository = reservationRepository;
		this.seatRepository = seatRepository;
		this.policyService = policyService;
	}

	/**
	 * @throws BusinessException INVALID_STATISTICS_PERIOD (400, 시작일 &gt; 종료일)
	 */
	public StatisticsResponse getStatistics(LocalDate from, LocalDate to) {
		if (from.isAfter(to)) {
			throw new BusinessException(ErrorCode.INVALID_STATISTICS_PERIOD);
		}
		OperatingHours hours = policyService.operatingHours();
		long seatCount = seatRepository.countByActiveTrue();
		List<OccupiedInterval> intervals = reservationRepository.findCheckedInIntervals(from.atStartOfDay(),
				to.plusDays(1).atStartOfDay());

		// (날짜, 시) 칸마다 사용 분을 모은다
		Map<LocalDate, long[]> usedByDateHour = new HashMap<>();
		for (OccupiedInterval interval : intervals) {
			accumulate(interval, from, to, hours, usedByDateHour);
		}

		int hoursPerDay = hours.closeHour() - hours.openHour();
		long dayCount = ChronoUnit.DAYS.between(from, to) + 1;

		List<DailyUtilization> daily = new ArrayList<>();
		long totalUsed = 0;
		for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
			long used = sum(usedByDateHour.get(date));
			long capacity = seatCount * hoursPerDay * 60L;
			daily.add(new DailyUtilization(date, used, capacity, rate(used, capacity)));
			totalUsed += used;
		}

		List<HourlyUtilization> hourly = new ArrayList<>();
		for (int hour = hours.openHour(); hour < hours.closeHour(); hour++) {
			long used = 0;
			for (long[] byHour : usedByDateHour.values()) {
				used += byHour[hour];
			}
			long capacity = seatCount * 60L * dayCount;
			hourly.add(new HourlyUtilization(hour, used, capacity, rate(used, capacity)));
		}

		return new StatisticsResponse(from, to, seatCount, hours.label(), totalUsed > 0, daily, hourly);
	}

	/** 점유 구간을 1시간 칸으로 나눠, 조회 기간·운영 시간 안의 겹친 분만 더한다 */
	private static void accumulate(OccupiedInterval interval, LocalDate from, LocalDate to, OperatingHours hours,
			Map<LocalDate, long[]> usedByDateHour) {
		LocalDateTime slotStart = interval.startAt().truncatedTo(ChronoUnit.HOURS);
		while (slotStart.isBefore(interval.endAt())) {
			LocalDateTime slotEnd = slotStart.plusHours(1);
			LocalDate date = slotStart.toLocalDate();
			int hour = slotStart.getHour();
			boolean inPeriod = !date.isBefore(from) && !date.isAfter(to);
			boolean inOperatingHours = hour >= hours.openHour() && hour < hours.closeHour();
			if (inPeriod && inOperatingHours) {
				LocalDateTime overlapStart = max(slotStart, interval.startAt());
				LocalDateTime overlapEnd = min(slotEnd, interval.endAt());
				usedByDateHour.computeIfAbsent(date, d -> new long[24])[hour] += Duration
					.between(overlapStart, overlapEnd)
					.toMinutes();
			}
			slotStart = slotEnd;
		}
	}

	private static long sum(long[] values) {
		if (values == null) {
			return 0;
		}
		long total = 0;
		for (long value : values) {
			total += value;
		}
		return total;
	}

	/** 백분율, 소수 첫째 자리 반올림. 분모가 0(활성 좌석 없음)이면 0 */
	static double rate(long used, long capacity) {
		if (capacity <= 0) {
			return 0.0;
		}
		return Math.round(used * 1000.0 / capacity) / 10.0;
	}

	private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
		return a.isAfter(b) ? a : b;
	}

	private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
		return a.isBefore(b) ? a : b;
	}

}
