package com.se.lsrs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.reservation.security.QrTokenProvider;
import com.se.lsrs.support.DemoLog;

/**
 * US-09 체크인 API 를 HTTP 경로·보안 필터까지 포함해 검증한다 (설계서 4장 POST /api/check-ins).
 * 키오스크 화면(checkInApi)이 보내는 요청과 같은 경로·헤더·본문을 쓴다.
 * 보안 필터를 끄지 않는다(@WithMockUser 없음): 단말기 키 인증(DeviceKeyFilter)과 JWT 필터 제외 설정을 함께 확인한다.
 * 현재 시각은 2026-12-01 10:00 으로 고정한다. 데이터: fixture-us11-13.sql.
 */
@SpringBootTest(properties = "app.device.key=" + CheckInApiIntegrationTest.DEVICE_KEY)
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, CheckInApiIntegrationTest.FixedClockConfig.class })
@Testcontainers(disabledWithoutDocker = true)
@Transactional
@Sql("/fixture-us11-13.sql")
class CheckInApiIntegrationTest {

	static final String DEVICE_KEY = "test-device-key-0123456789abcdef-0123";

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
	private QrTokenProvider qrTokenProvider;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private static String body(String qrToken) {
		return "{\"qrToken\":\"" + qrToken + "\"}";
	}

	@Test
	void 단말기_키로_QR_체크인하면_CHECKED_IN_이_된다_AC2() throws Exception {
		// 예약 31: 좌석 2(A-02), 09:50 시작 RESERVED → 10:00 은 체크인 가능 시간 안
		String qr = qrTokenProvider.generateToken(31L, 2L);

		mockMvc.perform(post("/api/check-ins").header("X-Device-Key", DEVICE_KEY)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(qr)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.reservationId").value(31))
			.andExpect(jsonPath("$.seatNo").value("A-02"))
			.andExpect(jsonPath("$.status").value("CHECKED_IN"))
			.andDo(DemoLog.api("US-09 AC2 키오스크 체크인"));

		assertThat(jdbcTemplate.queryForObject("select status from reservation where reservation_id = 31",
				String.class))
			.isEqualTo("CHECKED_IN");
	}

	@Test
	void 체크인_가능_시간이_지나면_거부된다_AC3() throws Exception {
		// 예약 32: 좌석 3, 09:30 시작 → 10:00 은 15분 초과
		String qr = qrTokenProvider.generateToken(32L, 3L);

		mockMvc.perform(post("/api/check-ins").header("X-Device-Key", DEVICE_KEY)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(qr)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CHECKIN_WINDOW_CLOSED"));
	}

	@Test
	void 단말기_키가_없거나_틀리면_401() throws Exception {
		String qr = qrTokenProvider.generateToken(31L, 2L);

		mockMvc.perform(post("/api/check-ins").contentType(MediaType.APPLICATION_JSON).content(body(qr)))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/check-ins").header("X-Device-Key", DEVICE_KEY + "x")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body(qr)))
			.andExpect(status().isUnauthorized());

		assertThat(jdbcTemplate.queryForObject("select status from reservation where reservation_id = 31",
				String.class))
			.isEqualTo("RESERVED");
	}

}
