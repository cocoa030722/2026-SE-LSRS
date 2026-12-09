package com.se.lsrs;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.reservation.repository.ReservationRepository;

@SpringBootTest(properties = {
        "spring.docker.compose.enabled=false",
        "app.noshow.scheduler.enabled=false"
})
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Sql(
        scripts = "/fixture-reservations.sql",
        config = @SqlConfig(
                transactionMode = SqlConfig.TransactionMode.ISOLATED
        )
)
class Us09Us10ConcurrencyTest {

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * US-09 / US-10 동시성 테스트.
     *
     * 같은 RESERVED 예약에 체크인과 자동 취소가
     * 동시에 실행되면 하나만 성공해야 한다.
     */
    @Test
    void 체크인과_자동취소_동시요청시_하나만_성공()
            throws Exception {

        // fixture의 11번 예약은 RESERVED 상태
        Long reservationId = 11L;

        // 체크인 허용 시간에 해당하는 시각
        LocalDateTime checkInTime =
                LocalDateTime.of(2026, 12, 2, 13, 5);

        // 자동 취소 조건을 만족시키는 기준 시각
        LocalDateTime cutoff =
                LocalDateTime.of(2026, 12, 2, 13, 16);

        // 각 스레드에서 별도 DB 트랜잭션 실행
        TransactionTemplate tx =
                new TransactionTemplate(transactionManager);

        var executor = Executors.newFixedThreadPool(2);

        // 두 작업을 최대한 동시에 시작하기 위한 장치
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            // 첫 번째 스레드: QR 체크인
            var checkInFuture = executor.submit(() -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("시작 대기 실패");
                }

                return tx.execute(status ->
                        reservationRepository.checkIn(
                                reservationId,
                                checkInTime,
                                checkInTime.minusMinutes(15)
                        )
                );
            });

            // 두 번째 스레드: 노쇼 자동 취소
            var cancelFuture = executor.submit(() -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("시작 대기 실패");
                }

                return tx.execute(status ->
                        reservationRepository.autoCancelNoShow(
                                reservationId,
                                cutoff
                        )
                );
            });

            // 양쪽 스레드가 준비되면 동시에 시작
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            int checkInResult =
                    checkInFuture.get(30, TimeUnit.SECONDS);

            int cancelResult =
                    cancelFuture.get(30, TimeUnit.SECONDS);

            // 두 UPDATE 중 정확히 하나만 성공해야 함
            assertEquals(1, checkInResult + cancelResult);

            // 실제 DB의 최종 예약 상태 확인
            String finalStatus = jdbcTemplate.queryForObject(
                    """
                    SELECT status
                    FROM reservation
                    WHERE reservation_id = ?
                    """,
                    String.class,
                    reservationId
            );

            if (checkInResult == 1) {
                assertEquals("CHECKED_IN", finalStatus);
            } else {
                assertEquals("AUTO_CANCELLED", finalStatus);
            }

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
}
