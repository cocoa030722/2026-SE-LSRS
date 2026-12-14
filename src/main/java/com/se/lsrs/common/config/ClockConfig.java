package com.se.lsrs.common.config;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 현재 시각은 주입된 Clock으로만 얻는다 (설계서 2장 Application 계층, NFR 4.2).
 * 테스트에서는 고정 Clock을 주입해 시간을 조작한다.
 *
 * 시연용: app.clock.fixed-time(예: 14:05)을 주면 서버 시각을 '서버를 켠 날의 그 시각'에 멈춘다.
 * 체크인 가능 시간·운영 시간·노쇼 판정이 실제 시각과 무관해져, 언제 시연해도 같은 장면이 나온다 (demo2/README.md).
 * 비워 두면(기본) 실제 시계를 쓴다.
 */
@Configuration
public class ClockConfig {

	private static final Logger log = LoggerFactory.getLogger(ClockConfig.class);

	@Bean
	public Clock clock(@Value("${app.clock.fixed-time:}") String fixedTime) {
		return create(fixedTime, LocalDate.now(), ZoneId.systemDefault());
	}

	static Clock create(String fixedTime, LocalDate today, ZoneId zone) {
		if (fixedTime == null || fixedTime.isBlank()) {
			return Clock.system(zone);
		}
		var fixedAt = today.atTime(LocalTime.parse(fixedTime.trim()));
		log.warn("[시연용] 서버 시각을 {} 에 고정합니다 (app.clock.fixed-time). 운영에서는 쓰지 않는다.", fixedAt);
		return Clock.fixed(fixedAt.atZone(zone).toInstant(), zone);
	}

}
