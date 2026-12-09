package com.se.lsrs.reservation.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.se.lsrs.policy.domain.PolicyKey;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.repository.ReservationRepository;

/**
 * US-10: 미체크인 예약 자동 취소 서비스.
 */
@Service
public class NoShowService {

    private static final Logger log =
            LoggerFactory.getLogger(NoShowService.class);

    private final ReservationRepository reservationRepository;
    private final NoShowProcessor noShowProcessor;
    private final PolicyService policyService;
    private final Clock clock;

    public NoShowService(
            ReservationRepository reservationRepository,
            NoShowProcessor noShowProcessor,
            PolicyService policyService,
            Clock clock) {

        this.reservationRepository = reservationRepository;
        this.noShowProcessor = noShowProcessor;
        this.policyService = policyService;
        this.clock = clock;
    }

    /**
     * 체크인 허용 시간이 지난 모든 RESERVED 예약을 처리한다.
     *
     * @return 실제 자동 취소된 예약 수
     */
    public int processNoShows() {

        // 1. 현재 시각
        LocalDateTime now = LocalDateTime.now(clock);

        // 2. DB 정책 조회
        int windowMinutes = policyService.getInt(
                PolicyKey.CHECKIN_WINDOW_MIN);

        int threshold = policyService.noShowThreshold();
        int restrictionDays = policyService.restrictionDays();

        // 3. 체크인 마감 기준 시각
        LocalDateTime cutoff =
                now.minusMinutes(windowMinutes);

        // 4. 자동 취소 대상 예약 조회
        List<Long> reservationIds =
                reservationRepository.findExpiredReservedIds(cutoff);

        int processedCount = 0;

        // 5. 예약별로 독립적인 트랜잭션 실행
        for (Long reservationId : reservationIds) {
            try {
                boolean processed = noShowProcessor.processOne(
                        reservationId,
                        now,
                        cutoff,
                        threshold,
                        restrictionDays
                );

                if (processed) {
                    processedCount++;
                }

            } catch (Exception e) {
                log.error(
                        "노쇼 처리 실패: reservationId={}",
                        reservationId,
                        e
                );
            }
        }

        // 6. 처리 결과 기록
        log.info(
                "노쇼 처리 완료: 조회={}건, 자동 취소={}건",
                reservationIds.size(),
                processedCount
        );

        return processedCount;
    }
}
