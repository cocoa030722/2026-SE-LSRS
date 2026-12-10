package com.se.lsrs.reservation.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.se.lsrs.reservation.domain.CancelReason;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;

/**
 * 진행 중 예약 = status ∈ {RESERVED, CHECKED_IN} AND endAt &gt; now (설계서 3장).
 * 좌석을 점유하는 예약 = 진행 중 예약 중 체크인 가능 시간이 지난 RESERVED 를 뺀 것.
 * 체크인 가능 시간(시작 + CHECKIN_WINDOW_MIN)이 지난 RESERVED 는 노쇼로 확정되어 스케줄러가 곧 AUTO_CANCELLED 로 바꾼다(FR-X-10).
 * 그래서 스케줄러를 기다리지 않고 바로 가용으로 본다(FR-X-13). 관리자 대시보드의 '빈 좌석' 판정과 같다(US-12).
 * 조건: r.status = CHECKED_IN OR r.startAt &gt;= checkinCutoff (checkinCutoff = now − 체크인 가능 시간).
 * 시간 구간 [startAt, endAt) 겹침 = r.startAt &lt; endAt AND r.endAt &gt; startAt (끝과 시작이 맞닿으면 겹치지 않음).
 */
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

	/** [startAt, endAt) 와 겹치는 진행 중 예약 전체. 좌석 그리드 상태 계산에 쓴다 (US-05) */
	@Query("""
			select new com.se.lsrs.reservation.repository.SeatOccupancy(r.seat.seatId, r.user.userId, r.status)
			from Reservation r
			where r.status in (com.se.lsrs.reservation.domain.ReservationStatus.RESERVED,
					com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN)
				and r.endAt > :now
				and (r.status = com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN
					or r.startAt >= :checkinCutoff)
				and r.startAt < :endAt and r.endAt > :startAt
			""")
	List<SeatOccupancy> findActiveOverlapping(LocalDateTime startAt, LocalDateTime endAt, LocalDateTime now,
			LocalDateTime checkinCutoff);

	/** 좌석에 [startAt, endAt) 와 겹치는 진행 중 예약이 있는지 (US-06 AC4). 좌석 행 잠금 뒤 호출한다. */
	@Query("""
			select count(r) > 0 from Reservation r
			where r.seat.seatId = :seatId
				and r.status in (com.se.lsrs.reservation.domain.ReservationStatus.RESERVED,
					com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN)
				and r.endAt > :now
				and (r.status = com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN
					or r.startAt >= :checkinCutoff)
				and r.startAt < :endAt and r.endAt > :startAt
			""")
	boolean existsActiveOverlapBySeat(Long seatId, LocalDateTime startAt, LocalDateTime endAt, LocalDateTime now,
			LocalDateTime checkinCutoff);

	/** 학생에게 [startAt, endAt) 와 겹치는 진행 중 예약이 있는지 (US-06 AC2, FR-R-11). 학생 행 잠금 뒤 호출한다. */
	@Query("""
			select count(r) > 0 from Reservation r
			where r.user.userId = :userId
				and r.status in (com.se.lsrs.reservation.domain.ReservationStatus.RESERVED,
					com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN)
				and r.endAt > :now
				and (r.status = com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN
					or r.startAt >= :checkinCutoff)
				and r.startAt < :endAt and r.endAt > :startAt
			""")
	boolean existsActiveOverlapByUser(Long userId, LocalDateTime startAt, LocalDateTime endAt, LocalDateTime now,
			LocalDateTime checkinCutoff);

	/** 내 예약 이력, 최신순(시작 시각 내림차순). status 가 null 이면 전체 (US-08 AC1·2) */
	@Query("""
			select r from Reservation r join fetch r.seat
			where r.user.userId = :userId and (:status is null or r.status = :status)
			order by r.startAt desc, r.reservationId desc
			""")
	List<Reservation> findMine(Long userId, ReservationStatus status);

	/** 학생에게 해당 상태의 예약이 하나라도 있는지. 회원 탈퇴 가능 여부 판단에 쓴다 (US-04 AC2) */
	boolean existsByUserUserIdAndStatusIn(Long userId, Collection<ReservationStatus> statuses);

	/** 본인 예약만 조회한다. 다른 학생의 예약은 존재 여부도 드러내지 않는다 (US-02 AC5, NFR 4.5). */
	Optional<Reservation> findByReservationIdAndUserUserId(Long reservationId, Long userId);

	/**
	 * 학생 직접 취소 (US-08 AC3·4). RESERVED 이고 시작 시각이 startAtFrom 이후(= 체크인 가능 시간 이내)일 때만
	 * CANCELLED 로 바꾸는 조건부 UPDATE. 체크인·자동 취소와 경합해도 한쪽만 반영된다 (설계서 3장).
	 *
	 * @return 반영된 행 수 (0 이면 이미 상태가 바뀐 예약)
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
			update Reservation r
			set r.status = com.se.lsrs.reservation.domain.ReservationStatus.CANCELLED,
				r.cancelReason = :reason,
				r.canceledBy = com.se.lsrs.reservation.domain.CanceledBy.STUDENT,
				r.penaltyApplied = false
			where r.reservationId = :reservationId
				and r.status = com.se.lsrs.reservation.domain.ReservationStatus.RESERVED
				and r.startAt >= :startAtFrom
			""")
	int cancelByStudent(Long reservationId, CancelReason reason, LocalDateTime startAtFrom);

	/**
	 * 관리자 강제 취소 (US-14 AC1·3). RESERVED 일 때만 CANCELLED 로 바꾸는 조건부 UPDATE (설계서 3장 상태 전이).
	 * 체크인·자동 취소와 경합해도 한쪽만 반영되며, 이 UPDATE 가 예약 행을 잠근다 (잠금 순서: 예약 행 → User).
	 *
	 * @return 반영된 행 수 (0 이면 이미 상태가 바뀐 예약)
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
			update Reservation r
			set r.status = com.se.lsrs.reservation.domain.ReservationStatus.CANCELLED,
				r.cancelReason = :reason,
				r.canceledBy = com.se.lsrs.reservation.domain.CanceledBy.ADMIN,
				r.penaltyApplied = :penaltyApplied
			where r.reservationId = :reservationId
				and r.status = com.se.lsrs.reservation.domain.ReservationStatus.RESERVED
			""")
	int cancelByAdmin(Long reservationId, CancelReason reason, boolean penaltyApplied);

	/**
	 * [from, to) 와 겹치는 CHECKED_IN 예약의 점유 구간 (US-15 가동률, 설계서 3장).
	 * CHECKED_IN 상태는 체크인(US-09)이 만든다. 종료 시각이 지난 CHECKED_IN 도 이용 완료로 포함한다.
	 */
	@Query("""
			select new com.se.lsrs.reservation.repository.OccupiedInterval(r.startAt, r.endAt)
			from Reservation r
			where r.status = com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN
				and r.startAt < :to and r.endAt > :from
			""")
	List<OccupiedInterval> findCheckedInIntervals(LocalDateTime from, LocalDateTime to);

	/**
	 * now 가 [startAt, endAt) 안에 있는 진행 중 예약 전체 (US-12 대시보드). 좌석 수와 상관없이 한 번만 조회한다.
	 * 체크인 대기(RESERVED, 시작 ≤ now ≤ 시작 + 체크인 가능 시간) 판정은 DashboardService 가 한다.
	 */
	@Query("""
			select new com.se.lsrs.reservation.repository.CurrentSeatReservation(r.seat.seatId, r.status, r.startAt)
			from Reservation r
			where r.status in (com.se.lsrs.reservation.domain.ReservationStatus.RESERVED,
					com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN)
				and r.startAt <= :now and r.endAt > :now
			""")
	List<CurrentSeatReservation> findInProgressAt(LocalDateTime now);

	/**
	 * 좌석 번호로 now 시점에 그 좌석을 예약·이용 중인 진행 중 예약 (US-13 AC1 좌석 번호 검색). 학생을 함께 읽는다.
	 */
	@Query("""
			select r from Reservation r join fetch r.user
			where r.seat.seatNo = :seatNo
				and r.status in (com.se.lsrs.reservation.domain.ReservationStatus.RESERVED,
					com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN)
				and r.startAt <= :now and r.endAt > :now
			""")
	List<Reservation> findInProgressBySeatNo(String seatNo, LocalDateTime now);

	/**
	 * 학생들의 진행 중 예약(endAt &gt; now), 시작 시각순. 학생 검색 결과에 붙여 강제 취소(US-14) 대상을 고르게 한다.
	 * 학생 수와 상관없이 한 번만 조회한다 (US-13).
	 */
	@Query("""
			select r from Reservation r join fetch r.seat
			where r.user.userId in :userIds
				and r.status in (com.se.lsrs.reservation.domain.ReservationStatus.RESERVED,
					com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN)
				and r.endAt > :now
			order by r.startAt asc, r.reservationId asc
			""")
	List<Reservation> findActiveByUserIds(Collection<Long> userIds, LocalDateTime now);


	/**
	 * US-09 QR 체크인.
	 * 상태가 RESERVED이고 체크인 가능 시간일 때만
	 * CHECKED_IN으로 변경한다.
	 *
	 * @return 변경된 예약 수 (성공하면 1, 실패하면 0)
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
        update Reservation r
        set r.status =
            com.se.lsrs.reservation.domain.ReservationStatus.CHECKED_IN,
            r.checkedInAt = :now
        where r.reservationId = :reservationId
            and r.status =
                com.se.lsrs.reservation.domain.ReservationStatus.RESERVED
            and r.startAt <= :now
            and r.startAt >= :earliestStart
            and r.endAt > :now
        """)
	int checkIn(
			Long reservationId,
			LocalDateTime now,
			LocalDateTime earliestStart);


	/**
	 * US-10: 체크인 허용 시간이 지난 RESERVED 예약 ID 조회.
	 *
	 * 예: 현재 14:16, 허용 시간 15분이면
	 * 14:01 이전에 시작한 예약이 대상이다.
	 */
	@Query("""
    select r.reservationId
    from Reservation r
    where r.status =
        com.se.lsrs.reservation.domain.ReservationStatus.RESERVED
      and r.startAt < :cutoff
    order by r.startAt asc, r.reservationId asc
    """)
	List<Long> findExpiredReservedIds(
			@Param("cutoff") LocalDateTime cutoff);

	/**
	 * US-10: 노쇼 예약 자동 취소.
	 *
	 * RESERVED 상태이며 체크인 마감 시간이 지난 경우에만
	 * AUTO_CANCELLED로 변경한다.
	 *
	 * @return 변경된 예약 수. 성공 1, 실패 0
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
    update Reservation r
    set r.status =
        com.se.lsrs.reservation.domain.ReservationStatus.AUTO_CANCELLED,
        r.canceledBy =
        com.se.lsrs.reservation.domain.CanceledBy.SYSTEM,
        r.penaltyApplied = true
    where r.reservationId = :reservationId
      and r.status =
        com.se.lsrs.reservation.domain.ReservationStatus.RESERVED
      and r.startAt < :cutoff
    """)
	int autoCancelNoShow(
			@Param("reservationId") Long reservationId,
			@Param("cutoff") LocalDateTime cutoff);

}
