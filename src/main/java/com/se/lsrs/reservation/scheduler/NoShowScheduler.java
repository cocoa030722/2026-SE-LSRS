package com.se.lsrs.reservation.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.se.lsrs.reservation.service.NoShowService;

/**
 * US-10: 10분마다 미체크인 예약 검사.
 *
 * NOSHOW_SCHEDULER_ENABLED=true일 때만 등록한다.
 */
@Component
@ConditionalOnProperty(
        prefix = "app.noshow.scheduler",
        name = "enabled",
        havingValue = "true"
)
public class NoShowScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(NoShowScheduler.class);

    private final NoShowService noShowService;

    public NoShowScheduler(NoShowService noShowService) {
        this.noShowService = noShowService;
    }

    /**
     * 기본 10분마다 실행 (00, 10, 20, 30, 40, 50분). 주기는 app.noshow.scheduler.cron 으로 바꾼다(시연용).
     */
    @Scheduled(cron = "${app.noshow.scheduler.cron:0 */10 * * * *}")
    public void run() {

        try {
            int count = noShowService.processNoShows();

            log.info(
                    "US-10 자동 취소 스케줄러 실행: {}건 처리",
                    count
            );

        } catch (Exception e) {
            log.error("US-10 자동 취소 스케줄러 오류", e);
        }
    }
}
