package com.se.lsrs.user.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.user.dto.AdminStudentResponse;
import com.se.lsrs.user.dto.RestrictionRequest;
import com.se.lsrs.user.service.AdminStudentService;

import jakarta.validation.Valid;

/**
 * 학생 검색 및 이용 제한 관리 API (설계서 4장, US-13).
 * /api/admin/** 의 관리자 권한 검사는 SecurityConfig(US-02)가 담당한다.
 */
@RestController
@RequestMapping("/api/admin/students")
public class AdminStudentController {

	private final AdminStudentService adminStudentService;

	public AdminStudentController(AdminStudentService adminStudentService) {
		this.adminStudentService = adminStudentService;
	}

	/** 학생 검색 ?studentNo=&seatNo= (AC1). 결과가 없으면 빈 배열 */
	@GetMapping
	public List<AdminStudentResponse> search(@RequestParam(required = false) String studentNo,
			@RequestParam(required = false) String seatNo) {
		return adminStudentService.search(studentNo, seatNo);
	}

	/** 이용 제한 수동 설정 {until} (AC2·3) */
	@PutMapping("/{studentId}/restriction")
	public AdminStudentResponse setRestriction(@PathVariable Long studentId,
			@Valid @RequestBody RestrictionRequest request) {
		return adminStudentService.setRestriction(studentId, request.until());
	}

	/** 이용 제한 수동 해제: release() (AC2·3) */
	@DeleteMapping("/{studentId}/restriction")
	public AdminStudentResponse releaseRestriction(@PathVariable Long studentId) {
		return adminStudentService.releaseRestriction(studentId);
	}

	/** 노쇼 카운터 초기화 (AC4) */
	@DeleteMapping("/{studentId}/no-show-count")
	public AdminStudentResponse resetNoShowCount(@PathVariable Long studentId) {
		return adminStudentService.resetNoShowCount(studentId);
	}

}
