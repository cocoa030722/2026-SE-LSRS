package com.se.lsrs;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.common.auth.CurrentUserProvider;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.support.DemoLog;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.repository.UserRepository;
import com.se.lsrs.user.service.RestrictionReleaseService;

import jakarta.persistence.EntityManager;

/**
 * US-11·12·13 전 계층 통합 테스트 (MySQL Testcontainers). 보안 필터는 @WithMockUser 로 통과시킨다.
 * 단위 테스트(목)로는 확인할 수 없는 JPQL 조회·정책 키(data.sql)·엔티티 저장을 실제 DB로 확인한다.
 * 현재 시각은 2026-12-01 10:00 으로 고정한다. 데이터: fixture-us11-13.sql.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, Us11Us12Us13IntegrationTest.FixedClockConfig.class })
@Testcontainers(disabledWithoutDocker = true)
@Transactional
@Sql("/fixture-us11-13.sql")
class Us11Us12Us13IntegrationTest {

	private static final ZoneId ZONE = ZoneId.systemDefault();

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClockConfig {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
		}

	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RestrictionReleaseService restrictionReleaseService;

	@Autowired
	private PolicyService policyService;

	/** 예약 생성(US-06 AC3)으로 이용 제한 반영을 확인할 때만 쓴다 */
	@MockitoBean
	private CurrentUserProvider currentUserProvider;

	private int queryInt(String sql) {
		entityManager.flush();
		return jdbcTemplate.queryForObject(sql, Integer.class);
	}

	private String queryString(String sql) {
		entityManager.flush();
		return jdbcTemplate.queryForObject(sql, String.class);
	}

	private ResultActions reserveAs(long userId, long seatId, String startAt, String endAt) throws Exception {
		given(currentUserProvider.currentUserId()).willReturn(userId);
		// 예약은 학생 전용 API 다 (SecurityConfig). 관리자로 실행하는 테스트 안에서도 학생 역할로 보낸다.
		return mockMvc.perform(post("/api/reservations").with(user("student" + userId).roles("STUDENT"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"seatId\":%d,\"startAt\":\"%s\",\"endAt\":\"%s\"}".formatted(seatId, startAt, endAt)));
	}

	// ---------------------------------------------------------------- US-11

	@Test
	@WithMockUser(roles = "STUDENT")
	void US11_노쇼_누적과_이용_제한() throws Exception {
		// 정책 키가 DB(data.sql)에 있다: 기준 3회, 제한 3일
		assertThat(policyService.noShowThreshold()).isEqualTo(3);
		assertThat(policyService.restrictionDays()).isEqualTo(3);

		// AC1: 기준 미만이면 카운터만 오른다 (학생 2: 노쇼 2 → 기준에서 1 모자람 상태를 만들기 위해 초기화 후 1회)
		User student = userRepository.findById(2L).orElseThrow();
		student.resetNoShowCount();
		student.addNoShow(NOW, policyService.noShowThreshold(), policyService.restrictionDays());
		assertThat(queryInt("select no_show_count from users where user_id = 2")).isOne();
		assertThat(queryInt("select count(*) from users where user_id = 2 and restricted_until is null")).isOne();

		// AC2: 기준에 도달하면 now + 3일까지 제한되고 DB에 저장된다
		student.addNoShow(NOW, policyService.noShowThreshold(), policyService.restrictionDays());
		student.addNoShow(NOW, policyService.noShowThreshold(), policyService.restrictionDays());
		assertThat(queryInt("select no_show_count from users where user_id = 2")).isEqualTo(3);
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 2"))
			.isEqualTo("2026-12-04 10:00");

		// AC3: 제한 중에는 예약할 수 없다 (US-06 AC3 와 연결)
		reserveAs(2L, 4, "2026-12-02T13:00:00", "2026-12-02T14:00:00").andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("USER_RESTRICTED"))
			.andExpect(jsonPath("$.message").value("이용 제한 중입니다. 2026-12-04 10:00 이후에 예약할 수 있습니다."))
			.andDo(DemoLog.api("US-11 AC3 제한 중 예약 거부"));

		// 제한 기간이 지난 학생(5)은 restrictedUntil 이 남아 있어도 예약할 수 있다
		reserveAs(5L, 4, "2026-12-02T13:00:00", "2026-12-02T14:00:00").andExpect(status().is2xxSuccessful());
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void US11_US14_패널티_강제_취소가_노쇼와_이용_제한에_반영된다() throws Exception {
		// 학생 2(노쇼 2)의 예약 33을 패널티 부여로 강제 취소 → 노쇼 3 → 3일 제한 (US-14 AC3 → US-11 AC2)
		mockMvc.perform(put("/api/admin/reservations/33/cancel").contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\":\"RULE_VIOLATION\",\"applyPenalty\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.penaltyApplied").value(true))
			.andDo(DemoLog.api("US-14 AC3 패널티 → 노쇼 기준 도달"));
		assertThat(queryInt("select no_show_count from users where user_id = 2")).isEqualTo(3);
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 2"))
			.isEqualTo("2026-12-04 10:00");
		// 학생 관리 화면(US-13)에도 바로 보인다: 취소된 예약은 목록에서 빠진다
		mockMvc.perform(get("/api/admin/students").param("studentNo", "20260012"))
			.andExpect(jsonPath("$[0].isRestricted").value(true))
			.andExpect(jsonPath("$[0].noShowCount").value(3))
			.andExpect(jsonPath("$[0].reservations.length()").value(1))
			.andExpect(jsonPath("$[0].reservations[0].reservationId").value(30));

		// 관리자가 더 길게 둔 수동 제한(US-13)은 패널티 노쇼로 줄어들지 않는다
		mockMvc.perform(put("/api/admin/students/1/restriction").contentType(MediaType.APPLICATION_JSON)
			.content("{\"until\":\"2026-12-31T00:00:00\"}"))
			.andExpect(status().isOk());
		mockMvc.perform(put("/api/admin/reservations/32/cancel").contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\":\"RULE_VIOLATION\",\"applyPenalty\":true}"))
			.andExpect(status().isOk());
		assertThat(queryInt("select no_show_count from users where user_id = 1")).isEqualTo(4);
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 1"))
			.isEqualTo("2026-12-31 00:00");
	}

	// ---------------------------------------------------------------- US-12

	@Test
	@WithMockUser(roles = "ADMIN")
	void US12_실시간_대시보드() throws Exception {
		// AC1: 활성 좌석 4, 사용 중 1(A-01), 대기 1(A-02), 잔여 2, 가동률 25.0
		// AC2: 비활성 좌석 B-02 는 빠지고, 체크인 가능 시간이 지난 A-03 과 미래 예약 B-01 은 빈 좌석
		mockMvc.perform(get("/api/admin/dashboard"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.totalSeats").value(4))
			.andExpect(jsonPath("$.summary.inUseSeats").value(1))
			.andExpect(jsonPath("$.summary.waitingSeats").value(1))
			.andExpect(jsonPath("$.summary.availableSeats").value(2))
			.andExpect(jsonPath("$.summary.utilizationRate").value(25.0))
			.andExpect(jsonPath("$.seatGrid.length()").value(4))
			.andExpect(jsonPath("$.seatGrid[0].seatNo").value("A-01"))
			.andExpect(jsonPath("$.seatGrid[0].status").value("IN_USE"))
			.andExpect(jsonPath("$.seatGrid[1].seatNo").value("A-02"))
			.andExpect(jsonPath("$.seatGrid[1].status").value("WAITING"))
			.andExpect(jsonPath("$.seatGrid[2].seatNo").value("A-03"))
			.andExpect(jsonPath("$.seatGrid[2].status").value("AVAILABLE"))
			.andExpect(jsonPath("$.seatGrid[3].seatNo").value("B-01"))
			.andExpect(jsonPath("$.seatGrid[3].status").value("AVAILABLE"))
			.andDo(DemoLog.api("US-12 AC1·2 대시보드"));

		// AC3: 상태 변화가 다음 조회에 바로 반영된다 (A-02 체크인, A-01 취소)
		jdbcTemplate.update("update reservation set status = 'CHECKED_IN', checked_in_at = '2026-12-01 09:55:00' where reservation_id = 31");
		jdbcTemplate.update("update reservation set status = 'CANCELLED', cancel_reason = 'OTHER', canceled_by = 'STUDENT' where reservation_id = 30");
		mockMvc.perform(get("/api/admin/dashboard"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.inUseSeats").value(1))
			.andExpect(jsonPath("$.summary.waitingSeats").value(0))
			.andExpect(jsonPath("$.summary.availableSeats").value(3))
			.andExpect(jsonPath("$.seatGrid[0].status").value("AVAILABLE"))
			.andExpect(jsonPath("$.seatGrid[1].status").value("IN_USE"))
			.andDo(DemoLog.api("US-12 AC3 즉시 반영"));
	}

	@Test
	@WithMockUser(roles = "STUDENT")
	void US12_US13_학생은_관리자_API를_호출할_수_없다() throws Exception {
		// US-12 AC4
		mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/students")).andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/admin/students/1/restriction")).andExpect(status().isForbidden());
		assertThat(queryInt("select no_show_count from users where user_id = 1")).isEqualTo(3);
	}

	// ---------------------------------------------------------------- US-13

	@Test
	@WithMockUser(roles = "ADMIN")
	void US13_학생_검색() throws Exception {
		// AC1: 조건이 없으면 탈퇴·관리자를 뺀 학생 전체, 학번순
		mockMvc.perform(get("/api/admin/students"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[0].loginId").value("20260011"))
			.andExpect(jsonPath("$[1].loginId").value("20260012"))
			.andExpect(jsonPath("$[2].loginId").value("20260015"));

		// AC1: 학번 검색. 노쇼·제한 상태와 진행 중 예약(끝난·취소된 예약 제외)을 시작 시각순으로 보여 준다
		mockMvc.perform(get("/api/admin/students").param("studentNo", "20260012"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].studentId").value(2))
			.andExpect(jsonPath("$[0].noShowCount").value(2))
			.andExpect(jsonPath("$[0].isRestricted").value(false))
			.andExpect(jsonPath("$[0].reservations.length()").value(2))
			.andExpect(jsonPath("$[0].reservations[0].reservationId").value(30))
			.andExpect(jsonPath("$[0].reservations[0].seatNo").value("A-01"))
			.andExpect(jsonPath("$[0].reservations[0].studentNo").value("20260012"))
			.andExpect(jsonPath("$[0].reservations[1].reservationId").value(33))
			.andDo(DemoLog.api("US-13 AC1 학번 검색"));

		// 제한 중인 학생, 제한 기간이 지난 학생
		mockMvc.perform(get("/api/admin/students").param("studentNo", "20260011"))
			.andExpect(jsonPath("$[0].isRestricted").value(true))
			.andExpect(jsonPath("$[0].noShowCount").value(3));
		mockMvc.perform(get("/api/admin/students").param("studentNo", "20260015"))
			.andExpect(jsonPath("$[0].isRestricted").value(false));

		// AC1: 좌석 번호 검색 = 지금 그 좌석을 예약·이용 중인 학생
		mockMvc.perform(get("/api/admin/students").param("seatNo", "A-02"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].loginId").value("20260015"))
			.andDo(DemoLog.api("US-13 AC1 좌석 번호 검색"));
		mockMvc.perform(get("/api/admin/students").param("seatNo", "A-03"))
			.andExpect(jsonPath("$[0].loginId").value("20260011"));

		// 지금 진행 중 예약이 없는 좌석, 학번·좌석 불일치, 없는 학번, 탈퇴·관리자 → 빈 배열
		mockMvc.perform(get("/api/admin/students").param("seatNo", "B-01")).andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/admin/students").param("seatNo", "A-02").param("studentNo", "20260011"))
			.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/admin/students").param("studentNo", "99999999"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0))
			.andDo(DemoLog.api("US-13 AC1 결과 없음"));
		mockMvc.perform(get("/api/admin/students").param("studentNo", "admin1")).andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/admin/students").param("studentNo", "WITHDRAWN_4"))
			.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void US13_이용_제한_설정과_해제() throws Exception {
		// AC2: 수동 제한 → DB 반영, 예약 거부
		mockMvc.perform(put("/api/admin/students/2/restriction").contentType(MediaType.APPLICATION_JSON)
			.content("{\"until\":\"2026-12-05T18:00:00\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.isRestricted").value(true))
			.andExpect(jsonPath("$.noShowCount").value(2))
			.andDo(DemoLog.api("US-13 AC2 수동 제한"));
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 2"))
			.isEqualTo("2026-12-05 18:00");
		reserveAs(2L, 4, "2026-12-02T13:00:00", "2026-12-02T14:00:00").andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("USER_RESTRICTED"));

		// AC3: 해제일 없음·과거·지금과 같음 → 400, 값은 그대로
		mockMvc.perform(put("/api/admin/students/1/restriction").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("해제일을 입력해 주세요."));
		mockMvc.perform(put("/api/admin/students/1/restriction").contentType(MediaType.APPLICATION_JSON)
			.content("{\"until\":\"2026-11-30T10:00:00\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("해제일은 현재 시각 이후여야 합니다."))
			.andDo(DemoLog.api("US-13 AC3 과거 해제일"));
		mockMvc.perform(put("/api/admin/students/1/restriction").contentType(MediaType.APPLICATION_JSON)
			.content("{\"until\":\"2026-12-01T10:00:00\"}"))
			.andExpect(status().isBadRequest());
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 1"))
			.isEqualTo("2026-12-03 10:00");

		// AC3: 없는 학생·관리자·탈퇴 계정 → 404
		for (long id : new long[] { 99L, 3L, 4L }) {
			mockMvc.perform(put("/api/admin/students/" + id + "/restriction").contentType(MediaType.APPLICATION_JSON)
				.content("{\"until\":\"2026-12-05T18:00:00\"}"))
				.andExpect(status().isNotFound());
		}

		// AC3: 제한 상태가 아닌 학생(제한 기간이 지난 학생 포함)의 해제 → 400
		mockMvc.perform(delete("/api/admin/students/5/restriction"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("USER_NOT_RESTRICTED"))
			.andDo(DemoLog.api("US-13 AC3 제한 아님"));

		// AC2: 수동 해제 = release(): 제한 해제 + 노쇼 0 → 즉시 예약 가능
		mockMvc.perform(delete("/api/admin/students/1/restriction"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.isRestricted").value(false))
			.andExpect(jsonPath("$.noShowCount").value(0))
			.andDo(DemoLog.api("US-13 AC2 수동 해제"));
		assertThat(queryInt("select count(*) from users where user_id = 1 and restricted_until is null and no_show_count = 0"))
			.isOne();
		reserveAs(1L, 4, "2026-12-02T15:00:00", "2026-12-02T16:00:00").andExpect(status().is2xxSuccessful());
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void US13_노쇼_이력_초기화() throws Exception {
		// AC4: 카운터만 0, 제한은 그대로
		mockMvc.perform(delete("/api/admin/students/1/no-show-count"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.noShowCount").value(0))
			.andExpect(jsonPath("$.isRestricted").value(true))
			.andDo(DemoLog.api("US-13 AC4 노쇼 초기화"));
		assertThat(queryInt("select no_show_count from users where user_id = 1")).isZero();
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 1"))
			.isEqualTo("2026-12-03 10:00");

		mockMvc.perform(delete("/api/admin/students/99/no-show-count")).andExpect(status().isNotFound());
	}

	@Test
	void US11_제한_기간이_끝나면_자동_해제되고_노쇼_카운터가_0이_된다() {
		// 학생 5: 제한 기간 지남(11-30 10:00). 카운터가 남아 있는 상황을 만든다. 학생 1: 12-03 까지 제한 중
		jdbcTemplate.update("update users set no_show_count = 3 where user_id = 5");

		int released = restrictionReleaseService.releaseExpired();

		assertThat(released).isOne();
		assertThat(queryInt("select count(*) from users where user_id = 5 and restricted_until is null and no_show_count = 0"))
			.isOne();
		assertThat(queryInt("select no_show_count from users where user_id = 1")).isEqualTo(3);
		assertThat(queryString("select date_format(restricted_until, '%Y-%m-%d %H:%i') from users where user_id = 1"))
			.isEqualTo("2026-12-03 10:00");
	}

}
