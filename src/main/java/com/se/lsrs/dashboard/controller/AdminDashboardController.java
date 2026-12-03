package com.se.lsrs.dashboard.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.dashboard.dto.DashboardResponse;
import com.se.lsrs.dashboard.service.DashboardService;

/**
 * 실시간 이용 현황 대시보드 API (설계서 4장 GET /api/admin/dashboard, US-12).
 * /api/admin/** 의 관리자 권한 검사(학생은 403, AC4)는 SecurityConfig(US-02)가 담당한다.
 */
@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

	private final DashboardService dashboardService;

	public AdminDashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping
	public DashboardResponse get() {
		return dashboardService.getDashboard();
	}

}
