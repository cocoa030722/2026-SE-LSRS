package com.se.lsrs.dashboard.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.dashboard.domain.DashboardSeatStatus;
import com.se.lsrs.dashboard.dto.DashboardResponse;
import com.se.lsrs.dashboard.service.DashboardService;
import com.se.lsrs.support.DemoLog;
import com.se.lsrs.user.config.SecurityConfig;
import com.se.lsrs.user.controller.AdminStudentController;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AdminStudentResponse;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.security.JwtProvider;
import com.se.lsrs.user.service.AdminStudentService;

/**
 * 대시보드(US-12)·학생 관리(US-13) API 의 권한 검사와 응답 형식.
 * 실제 SecurityConfig·JWT 필터에 실제로 발급한 토큰을 넣어 학생 토큰은 403 으로 거부되는지 확인한다 (US-12 AC4).
 */
@WebMvcTest(controllers = { AdminDashboardController.class, AdminStudentController.class })
@Import({ SecurityConfig.class, JwtProvider.class })
class AdminApiSecurityTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtProvider jwtProvider;

	@MockitoBean
	private UserRepository userRepository;

	@MockitoBean
	private DashboardService dashboardService;

	@MockitoBean
	private AdminStudentService adminStudentService;

	private String bearer(String loginId, Role role) {
		User user = new User(loginId, loginId + "@test.ac.kr", "hash", role, UserStatus.ACTIVE);
		given(userRepository.findByLoginId(loginId)).willReturn(Optional.of(user));
		return "Bearer " + jwtProvider.generateAccessToken(user);
	}

	@Test
	void 학생_토큰으로_대시보드를_호출하면_403_US12_AC4() throws Exception {
		mockMvc.perform(get("/api/admin/dashboard").header("Authorization", bearer("20260001", Role.STUDENT)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
			.andDo(DemoLog.api("US-12 AC4 학생 토큰으로 대시보드 → 403"));
	}

	@Test
	void 학생_토큰으로_학생_관리_API를_호출하면_403() throws Exception {
		String student = bearer("20260001", Role.STUDENT);
		mockMvc.perform(get("/api/admin/students").header("Authorization", student))
			.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/admin/students/1/restriction").header("Authorization", student))
			.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/admin/students/1/no-show-count").header("Authorization", student))
			.andExpect(status().isForbidden());
	}

	@Test
	void 토큰_없이_호출하면_401() throws Exception {
		mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
	}

	@Test
	void 관리자는_대시보드를_조회한다_US12_AC1_AC2() throws Exception {
		given(dashboardService.getDashboard()).willReturn(new DashboardResponse(
				new DashboardResponse.Summary(2, 1, 0, 1, 50.0),
				List.of(new DashboardResponse.SeatCell(1L, "A-01", "A", 1, 1, DashboardSeatStatus.IN_USE),
						new DashboardResponse.SeatCell(2L, "A-02", "A", 1, 2, DashboardSeatStatus.WAITING))));

		mockMvc.perform(get("/api/admin/dashboard").header("Authorization", bearer("admin1", Role.ADMIN)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.totalSeats").value(2))
			.andExpect(jsonPath("$.summary.inUseSeats").value(1))
			.andExpect(jsonPath("$.summary.availableSeats").value(0))
			.andExpect(jsonPath("$.summary.waitingSeats").value(1))
			.andExpect(jsonPath("$.summary.utilizationRate").value(50.0))
			.andExpect(jsonPath("$.seatGrid[0].seatNo").value("A-01"))
			.andExpect(jsonPath("$.seatGrid[0].gridRow").value(1))
			.andExpect(jsonPath("$.seatGrid[1].status").value("WAITING"))
			.andDo(DemoLog.api("US-12 대시보드"));
	}

	@Test
	void 관리자는_학생을_검색한다_US13_AC1() throws Exception {
		LocalDateTime until = LocalDateTime.of(2026, 12, 4, 10, 0);
		given(adminStudentService.search("20260001", null)).willReturn(List.of(new AdminStudentResponse(1L,
				"20260001", UserStatus.ACTIVE, 3, until, true, List.of())));

		mockMvc.perform(get("/api/admin/students").param("studentNo", "20260001")
			.header("Authorization", bearer("admin1", Role.ADMIN)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].studentId").value(1))
			.andExpect(jsonPath("$[0].loginId").value("20260001"))
			.andExpect(jsonPath("$[0].status").value("ACTIVE"))
			.andExpect(jsonPath("$[0].noShowCount").value(3))
			.andExpect(jsonPath("$[0].restrictedUntil").value("2026-12-04T10:00:00"))
			.andExpect(jsonPath("$[0].isRestricted").value(true))
			.andDo(DemoLog.api("US-13 AC1 학번 검색"));
	}

	@Test
	void 해제일이_없거나_과거면_400_US13_AC3() throws Exception {
		String admin = bearer("admin1", Role.ADMIN);
		mockMvc.perform(put("/api/admin/students/1/restriction").header("Authorization", admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value("해제일을 입력해 주세요."));

		LocalDateTime past = LocalDateTime.of(2020, 1, 1, 0, 0);
		given(adminStudentService.setRestriction(1L, past))
			.willThrow(new BusinessException(ErrorCode.INVALID_INPUT, "해제일은 현재 시각 이후여야 합니다."));
		mockMvc.perform(put("/api/admin/students/1/restriction").header("Authorization", admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"until\":\"2020-01-01T00:00:00\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value("해제일은 현재 시각 이후여야 합니다."))
			.andDo(DemoLog.api("US-13 AC3 과거 해제일"));
	}

	@Test
	void 제한_상태가_아닌_학생의_해제는_400_US13_AC3() throws Exception {
		given(adminStudentService.releaseRestriction(2L))
			.willThrow(new BusinessException(ErrorCode.USER_NOT_RESTRICTED));

		mockMvc.perform(delete("/api/admin/students/2/restriction")
			.header("Authorization", bearer("admin1", Role.ADMIN)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("USER_NOT_RESTRICTED"))
			.andExpect(jsonPath("$.message").value("이용 제한 상태가 아닌 학생입니다."))
			.andDo(DemoLog.api("US-13 AC3 제한 아닌 학생 해제"));
	}

}
