package com.se.lsrs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.support.DemoLog;

import jakarta.persistence.EntityManager;

/**
 * US-14·15·16 전 계층 통합 테스트 (MySQL Testcontainers). 보안 필터는 @WithMockUser 로 통과시킨다.
 * 현재 시각은 2026-12-01 10:00 으로 고정한다. 데이터: fixture-admin.sql, 운영 시간은 data.sql 기본값 05:00~24:00.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, Us14Us15Us16IntegrationTest.FixedClockConfig.class })
@Testcontainers(disabledWithoutDocker = true)
@Transactional
@Sql("/fixture-admin.sql")
class Us14Us15Us16IntegrationTest {

	private static final ZoneId ZONE = ZoneId.systemDefault();

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClockConfig {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(LocalDateTime.of(2026, 12, 1, 10, 0).atZone(ZONE).toInstant(), ZONE);
		}

	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	/** 테스트 트랜잭션 안의 JPA 변경(더티 체킹)을 JDBC 조회 전에 DB로 내보낸다 */
	@Autowired
	private EntityManager entityManager;

	private static String json(String body) {
		return body.replace('\'', '"');
	}

	private int queryInt(String sql) {
		entityManager.flush();
		return jdbcTemplate.queryForObject(sql, Integer.class);
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void US14_관리자_강제_취소() throws Exception {
		// AC2: 사유 미선택이면 처리하지 않는다
		mockMvc.perform(put("/api/admin/reservations/20/cancel").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'applyPenalty':false}")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("강제 취소 사유를 선택해 주세요."))
			.andDo(DemoLog.api("US-14 AC2 사유 미선택"));
		// 학생 사유는 받지 않는다
		mockMvc.perform(put("/api/admin/reservations/20/cancel").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'reason':'SCHEDULE_CHANGE','applyPenalty':false}")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_CANCEL_REASON"));
		assertThat(queryInt("select count(*) from reservation where reservation_id = 20 and status = 'RESERVED'"))
			.isOne();

		// AC1·3: 취소되고 사유·주체·패널티 여부가 기록된다
		mockMvc.perform(put("/api/admin/reservations/20/cancel").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'reason':'FACILITY_INSPECTION','applyPenalty':true}")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CANCELLED"))
			.andExpect(jsonPath("$.cancelReason").value("FACILITY_INSPECTION"))
			.andExpect(jsonPath("$.canceledBy").value("ADMIN"))
			.andExpect(jsonPath("$.penaltyApplied").value(true))
			.andExpect(jsonPath("$.studentNo").value("20260001"))
			.andDo(DemoLog.api("US-14 AC1·3 강제 취소"));
		// AC1: 좌석이 즉시 가용 (진행 중 예약에서 빠짐)
		assertThat(queryInt(
				"select count(*) from reservation where seat_id = 1 and status in ('RESERVED','CHECKED_IN') and start_at < '2026-12-02 15:00:00' and end_at > '2026-12-02 13:00:00'"))
			.isZero();
		// AC3: 패널티를 부여하면 학생에게 노쇼 1회가 반영된다 (US-11 addNoShow). 기준(3회) 미만이라 제한은 없다
		assertThat(queryInt("select no_show_count from users where user_id = 1")).isOne();
		assertThat(queryInt("select count(*) from users where user_id = 1 and restricted_until is null")).isOne();

		// AC4: 이미 취소된 예약·없는 예약은 거부
		mockMvc.perform(put("/api/admin/reservations/20/cancel").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'reason':'OTHER','applyPenalty':false}")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("이미 취소된 예약입니다."))
			.andDo(DemoLog.api("US-14 AC4 이미 취소"));
		mockMvc.perform(put("/api/admin/reservations/999/cancel").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'reason':'OTHER','applyPenalty':false}")))
			.andExpect(status().isNotFound())
			.andDo(DemoLog.api("US-14 AC4 없는 예약"));
	}

	@Test
	@WithMockUser(roles = "STUDENT")
	void 학생은_관리자_API를_호출할_수_없다() throws Exception {
		mockMvc.perform(put("/api/admin/reservations/20/cancel").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'reason':'OTHER','applyPenalty':false}")))
			.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/statistics").param("from", "2026-11-30").param("to", "2026-12-01"))
			.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/admin/users/1/role").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'role':'ADMIN'}")))
			.andExpect(status().isForbidden());
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void US15_좌석_사용_통계() throws Exception {
		// 좌석 2개 × 19시간(05~24) × 60분 = 하루 2280분. 각 날짜 120분 → 5.3%
		mockMvc.perform(get("/api/admin/statistics").param("from", "2026-11-30").param("to", "2026-12-01"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasData").value(true))
			.andExpect(jsonPath("$.activeSeatCount").value(2))
			.andExpect(jsonPath("$.daily.length()").value(2))
			.andExpect(jsonPath("$.daily[0].date").value("2026-11-30"))
			.andExpect(jsonPath("$.daily[0].usedMinutes").value(120))
			.andExpect(jsonPath("$.daily[0].capacityMinutes").value(2280))
			.andExpect(jsonPath("$.daily[0].utilizationRate").value(5.3))
			.andExpect(jsonPath("$.daily[1].usedMinutes").value(120))
			.andDo(DemoLog.api("US-15 AC1 날짜별 가동률"));

		// AC2: 특정 날짜의 시간대별 (05시부터 23시까지 19칸). 12-01 09시대·10시대가 각각 60/120 = 50%
		mockMvc.perform(get("/api/admin/statistics").param("from", "2026-12-01").param("to", "2026-12-01"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hourly.length()").value(19))
			.andExpect(jsonPath("$.hourly[4].hour").value(9))
			.andExpect(jsonPath("$.hourly[4].utilizationRate").value(50.0))
			.andExpect(jsonPath("$.hourly[5].utilizationRate").value(50.0))
			.andExpect(jsonPath("$.hourly[6].utilizationRate").value(0.0))
			.andDo(DemoLog.api("US-15 AC2 시간대별 가동률"));

		// AC4: 데이터 없음
		mockMvc.perform(get("/api/admin/statistics").param("from", "2026-12-10").param("to", "2026-12-12"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasData").value(false))
			.andDo(DemoLog.api("US-15 AC4 데이터 없음"));

		// 잘못된 기간·누락
		mockMvc.perform(get("/api/admin/statistics").param("from", "2026-12-02").param("to", "2026-12-01"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_STATISTICS_PERIOD"));
		mockMvc.perform(get("/api/admin/statistics").param("from", "2026-12-01"))
			.andExpect(status().isBadRequest());
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void US16_관리자_권한_부여_회수() throws Exception {
		// 대상 찾기: 탈퇴 계정은 보이지 않는다
		mockMvc.perform(get("/api/admin/users").param("role", "ADMIN"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].loginId").value("admin1"));
		mockMvc.perform(get("/api/admin/users"))
			.andExpect(jsonPath("$.length()").value(3));

		// AC3: 마지막 관리자는 회수할 수 없다
		mockMvc.perform(put("/api/admin/users/3/role").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'role':'STUDENT'}")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("LAST_ADMIN_REVOKE_NOT_ALLOWED"))
			.andDo(DemoLog.api("US-16 AC3 마지막 관리자 회수"));

		// AC1: 부여하면 역할이 바뀌고 tokenVersion 이 올라 기존 토큰이 무효가 된다 → 다음 로그인부터 반영
		mockMvc.perform(put("/api/admin/users/1/role").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'role':'ADMIN'}")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("ADMIN"))
			.andDo(DemoLog.api("US-16 AC1 권한 부여"));
		assertThat(queryInt("select token_version from users where user_id = 1")).isOne();

		// AC2: 관리자가 둘이 되면 회수할 수 있다
		mockMvc.perform(put("/api/admin/users/3/role").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'role':'STUDENT'}")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("STUDENT"));
		assertThat(queryInt("select token_version from users where user_id = 3")).isOne();

		// 없는 사용자·탈퇴 사용자
		mockMvc.perform(put("/api/admin/users/4/role").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'role':'ADMIN'}")))
			.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/admin/users/1/role").contentType(MediaType.APPLICATION_JSON)
			.content(json("{'role':'OWNER'}")))
			.andExpect(status().isBadRequest());
	}

}
