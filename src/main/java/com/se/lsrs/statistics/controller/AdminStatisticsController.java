package com.se.lsrs.statistics.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.statistics.dto.StatisticsResponse;
import com.se.lsrs.statistics.service.StatisticsService;

/**
 * 좌석 사용 통계 API (설계서 4장 GET /api/admin/statistics?from=&to=, US-15).
 * /api/admin/** 의 관리자 권한 검사는 SecurityConfig(US-02)가 담당한다.
 */
@RestController
@RequestMapping("/api/admin/statistics")
public class AdminStatisticsController {

	private final StatisticsService statisticsService;

	public AdminStatisticsController(StatisticsService statisticsService) {
		this.statisticsService = statisticsService;
	}

	/** from·to 는 yyyy-MM-dd, 양 끝 날짜를 포함한다. 빠지거나 형식이 틀리면 400 */
	@GetMapping
	public StatisticsResponse get(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return statisticsService.getStatistics(from, to);
	}

}
