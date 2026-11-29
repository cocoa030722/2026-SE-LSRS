package com.se.lsrs.user.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.dto.AdminUserResponse;
import com.se.lsrs.user.dto.RoleChangeRequest;
import com.se.lsrs.user.service.AdminUserService;

import jakarta.validation.Valid;

/**
 * 관리자 권한 관리 API (US-16). /api/admin/** 의 관리자 권한 검사는 SecurityConfig(US-02)가 담당한다.
 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

	private final AdminUserService adminUserService;

	public AdminUserController(AdminUserService adminUserService) {
		this.adminUserService = adminUserService;
	}

	/**
	 * 권한 변경 대상 찾기 (?loginId=&role=).
	 * 설계서 4장 목록에 없는 보조 엔드포인트다. 학생 검색(US-13)은 학생만 보여 주므로 관리자를 찾을 수 없어 따로 둔다.
	 */
	@GetMapping
	public List<AdminUserResponse> search(@RequestParam(required = false) String loginId,
			@RequestParam(required = false) Role role) {
		return adminUserService.search(loginId, role);
	}

	/** 권한 부여·회수 {role} (설계서 4장, US-16 AC1~3) */
	@PutMapping("/{userId}/role")
	public AdminUserResponse changeRole(@PathVariable Long userId, @Valid @RequestBody RoleChangeRequest request) {
		return adminUserService.changeRole(userId, request.role());
	}

}
