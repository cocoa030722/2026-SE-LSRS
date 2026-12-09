package com.se.lsrs;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.se.lsrs.reservation.repository.ReservationRepository;

/**
 * US-09, US-10 DB 통합 테스트
 *
 * 실제 개발 DB가 아닌 Testcontainers MySQL 사용
 */
@SpringBootTest(properties = {
        "spring.docker.compose.enabled=false",
        "app.noshow.scheduler.enabled=false"
})
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
@Sql("/fixture-reservations.sql")
class Us09Us10RepositoryIntegrationTest {

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String statusOf(Long reservationId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM reservation WHERE reservation_id = ?",
                String.class,
                reservationId
        );
    }

    /**
     * US-09: 정상 시간에 체크인하면
     * RESERVED -> CHECKED_IN
     */
    @Test
    void 정상_체크인_상태변경() {

        // 예약 11번: 12월 2일 13:00 시작
        LocalDateTime now =
                LocalDateTime.of(2026, 12, 2, 13, 5);

        LocalDateTime earliestStart =
                now.minusMinutes(15);

        int updated = reservationRepository.checkIn(
                11L, now, earliestStart
        );

        assertEquals(1, updated);
        assertEquals("CHECKED_IN", statusOf(11L));

        LocalDateTime checkedInAt =
                jdbcTemplate.queryForObject(
                        """
                        SELECT checked_in_at
                        FROM reservation
                        WHERE reservation_id = ?
                        """,
                        (rs, rowNum) ->
                                rs.getTimestamp(1).toLocalDateTime(),
                        11L
                );

        assertEquals(now, checkedInAt);
    }

    /**
     * US-09: 시작 후 15분이 지나면
     * 체크인 불가
     */
    @Test
    void 체크인_시간초과_거부() {

        LocalDateTime now =
                LocalDateTime.of(2026, 12, 2, 13, 16);

        int updated = reservationRepository.checkIn(
                11L,
                now,
                now.minusMinutes(15)
        );

        assertEquals(0, updated);
        assertEquals("RESERVED", statusOf(11L));
    }

    /**
     * US-10: 노쇼 예약 자동 취소
     */
    @Test
    void 노쇼_예약_자동취소() {

        // 예약 13번: 12월 3일 09:00 시작
        LocalDateTime cutoff =
                LocalDateTime.of(2026, 12, 3, 9, 16);

        int updated =
                reservationRepository.autoCancelNoShow(
                        13L, cutoff
                );

        assertEquals(1, updated);
        assertEquals("AUTO_CANCELLED", statusOf(13L));

        String canceledBy = jdbcTemplate.queryForObject(
                """
                SELECT canceled_by
                FROM reservation
                WHERE reservation_id = ?
                """,
                String.class,
                13L
        );

        Boolean penaltyApplied =
                jdbcTemplate.queryForObject(
                        """
                        SELECT penalty_applied
                        FROM reservation
                        WHERE reservation_id = ?
                        """,
                        Boolean.class,
                        13L
                );

        assertEquals("SYSTEM", canceledBy);
        assertEquals(Boolean.TRUE, penaltyApplied);
    }

    /**
     * US-10: 동일 예약을 다시 취소해도
     * 두 번째 UPDATE는 실패
     */
    @Test
    void 자동취소_중복처리_방지() {

        LocalDateTime cutoff =
                LocalDateTime.of(2026, 12, 3, 9, 16);

        int first = reservationRepository.autoCancelNoShow(
                13L, cutoff
        );

        int second = reservationRepository.autoCancelNoShow(
                13L, cutoff
        );

        assertEquals(1, first);
        assertEquals(0, second);
    }

    /**
     * US-09/10: 체크인된 예약은
     * 자동 취소하지 않음
     */
    @Test
    void 체크인된_예약_자동취소_방지() {

        // 예약 10번은 이미 CHECKED_IN 상태
        LocalDateTime cutoff =
                LocalDateTime.of(2026, 12, 1, 9, 20);

        int updated =
                reservationRepository.autoCancelNoShow(
                        10L, cutoff
                );

        assertEquals(0, updated);
        assertEquals("CHECKED_IN", statusOf(10L));
    }

    /**
     * US-10: 마감된 RESERVED 예약만 조회
     */
    @Test
    void 자동취소_대상_예약_조회() {

        LocalDateTime cutoff =
                LocalDateTime.of(2026, 12, 3, 9, 15);

        List<Long> ids =
                reservationRepository.findExpiredReservedIds(
                        cutoff
                );

        assertEquals(List.of(11L, 13L), ids);
    }
}
