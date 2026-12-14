package com.se.lsrs.user.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.se.lsrs.user.service.RestrictionReleaseService;

/**
 * US-11 AC2: 10분마다 해제 시각이 지난 이용 제한을 풀고 노쇼 카운터를 0으로 만든다.
 * 노쇼 자동 취소 스케줄러(US-10)와 같은 설정(app.noshow.scheduler.enabled)으로 켜고 끈다.
 */
@Component
@ConditionalOnProperty(prefix = "app.noshow.scheduler", name = "enabled", havingValue = "true")
public class RestrictionReleaseScheduler {

	private static final Logger log = LoggerFactory.getLogger(RestrictionReleaseScheduler.class);

	private final RestrictionReleaseService restrictionReleaseService;

	public RestrictionReleaseScheduler(RestrictionReleaseService restrictionReleaseService) {
		this.restrictionReleaseService = restrictionReleaseService;
	}

	@Scheduled(cron = "${app.noshow.scheduler.cron:0 */10 * * * *}")
	public void run() {
		try {
			restrictionReleaseService.releaseExpired();
		}
		catch (RuntimeException e) {
			log.error("US-11 이용 제한 자동 해제 스케줄러 오류", e);
		}
	}

}
