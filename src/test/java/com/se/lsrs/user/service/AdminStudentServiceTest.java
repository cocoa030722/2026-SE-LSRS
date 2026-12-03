package com.se.lsrs.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.seat.domain.Seat;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AdminStudentResponse;
import com.se.lsrs.user.repository.UserRepository;

/** 학생 검색 및 이용 제한 관리 (US-13) 단위 테스트. 현재 시각은 2026-12-01 10:00 으로 고정한다. */
@ExtendWith(MockitoExtension.class)
class AdminStudentServiceTest {

	private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

	private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

	@Mock
	private UserRepository userRepository;

	@Mock
	private ReservationRepository reservationRepository;

	private AdminStudentService adminStudentService;

	@BeforeEach
	void setUp() {
		adminStudentService = new AdminStudentService(userRepository, reservationRepository, CLOCK);
		lenient().when(reservationRepository.findActiveByUserIds(anyList(), any())).thenReturn(List.of());
	}

	/** 저장된 학생처럼 userId 를 채운다 (학번 끝자리) */
	private static User student(String loginId) {
		User user = new User(loginId, loginId + "@test.ac.kr", "hash", Role.STUDENT, UserStatus.ACTIVE);
		ReflectionTestUtils.setField(user, "userId", Long.parseLong(loginId.substring(loginId.length() - 1)));
		return user;
	}

	private static User restrictedStudent(String loginId) {
		User user = student(loginId);
		for (int i = 0; i < 3; i++) {
			user.addNoShow(NOW.minusHours(1), 3, 3);
		}
		return user;
	}

	private static Reservation reservation(long id, User user, String seatNo, ReservationStatus status) {
		Seat seat = mock(Seat.class);
		lenient().when(seat.getSeatNo()).thenReturn(seatNo);
		Reservation reservation = mock(Reservation.class);
		lenient().when(reservation.getReservationId()).thenReturn(id);
		lenient().when(reservation.getUser()).thenReturn(user);
		lenient().when(reservation.getSeat()).thenReturn(seat);
		lenient().when(reservation.getStatus()).thenReturn(status);
		lenient().when(reservation.getStartAt()).thenReturn(NOW.minusHours(1));
		lenient().when(reservation.getEndAt()).thenReturn(NOW.plusHours(1));
		return reservation;
	}

	// ── 검색 (AC1) ──────────────────────────────────────────────

	@Test
	@DisplayName("AC1: 학번 검색은 일치하는 학생만 보여 주고 상태·제한 여부·노쇼 횟수를 담는다")
	void searchByStudentNo() {
		User restricted = restrictedStudent("20260001");
		given(userRepository.searchStudents("20260001")).willReturn(List.of(restricted));

		List<AdminStudentResponse> result = adminStudentService.search(" 20260001 ", null);

		assertThat(result).singleElement().satisfies(r -> {
			assertThat(r.loginId()).isEqualTo("20260001");
			assertThat(r.status()).isEqualTo(UserStatus.ACTIVE);
			assertThat(r.noShowCount()).isEqualTo(3);
			assertThat(r.restricted()).isTrue();
			assertThat(r.restrictedUntil()).isEqualTo(NOW.minusHours(1).plusDays(3));
		});
		verify(reservationRepository, never()).findInProgressBySeatNo(any(), any());
	}

	@Test
	@DisplayName("AC1: 좌석 번호 검색은 지금 그 좌석을 예약·이용 중인 학생과 그 예약을 보여 준다")
	void searchBySeatNo() {
		User user = student("20260002");
		Reservation current = reservation(30L, user, "A-01", ReservationStatus.CHECKED_IN);
		given(reservationRepository.findInProgressBySeatNo("A-01", NOW)).willReturn(List.of(current));
		given(reservationRepository.findActiveByUserIds(anyList(), any())).willReturn(List.of(current));

		List<AdminStudentResponse> result = adminStudentService.search(null, "A-01");

		assertThat(result).singleElement().satisfies(r -> {
			assertThat(r.loginId()).isEqualTo("20260002");
			assertThat(r.restricted()).isFalse();
			assertThat(r.reservations()).singleElement().satisfies(res -> {
				assertThat(res.reservationId()).isEqualTo(30L);
				assertThat(res.seatNo()).isEqualTo("A-01");
				assertThat(res.studentNo()).isEqualTo("20260002");
				assertThat(res.status()).isEqualTo(ReservationStatus.CHECKED_IN);
			});
		});
		verify(userRepository, never()).searchStudents(any());
	}

	@Test
	@DisplayName("AC1: 학번과 좌석 번호를 함께 주면 둘 다 맞는 학생만 보여 준다")
	void searchBySeatNoAndStudentNo() {
		Reservation current = reservation(30L, student("20260002"), "A-01", ReservationStatus.RESERVED);
		given(reservationRepository.findInProgressBySeatNo("A-01", NOW)).willReturn(List.of(current));

		assertThat(adminStudentService.search("20260009", "A-01")).isEmpty();
		assertThat(adminStudentService.search("20260002", "A-01")).hasSize(1);
	}

	@Test
	@DisplayName("AC1: 결과가 없으면 404 가 아니라 빈 목록이다")
	void emptyResult() {
		given(userRepository.searchStudents("99999999")).willReturn(List.of());
		given(reservationRepository.findInProgressBySeatNo("Z-99", NOW)).willReturn(List.of());

		assertThat(adminStudentService.search("99999999", "")).isEmpty();
		assertThat(adminStudentService.search(null, "Z-99")).isEmpty();
	}

	// ── 제한 설정 (AC2·3) ───────────────────────────────────────

	@Test
	@DisplayName("AC2: 관리자가 해제일을 정해 이용 제한을 설정한다")
	void setsRestriction() {
		User user = student("20260001");
		given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));
		LocalDateTime until = NOW.plusDays(5);

		AdminStudentResponse result = adminStudentService.setRestriction(1L, until);

		assertThat(user.getRestrictedUntil()).isEqualTo(until);
		assertThat(result.restricted()).isTrue();
		assertThat(result.restrictedUntil()).isEqualTo(until);
	}

	@Test
	@DisplayName("AC3: 해제일이 과거(또는 지금)이면 400 INVALID_INPUT 으로 거부한다")
	void rejectsPastUntil() {
		assertThatThrownBy(() -> adminStudentService.setRestriction(1L, NOW.minusMinutes(1)))
			.isInstanceOfSatisfying(BusinessException.class, e -> {
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
				assertThat(e.getMessage()).isEqualTo("해제일은 현재 시각 이후여야 합니다.");
			});
		assertThatThrownBy(() -> adminStudentService.setRestriction(1L, NOW))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		verifyNoInteractions(userRepository);
	}

	@Test
	@DisplayName("AC3: 존재하지 않는 학생(관리자·탈퇴 계정 포함)은 404")
	void rejectsMissingStudent() {
		given(userRepository.findByIdForUpdate(9L)).willReturn(Optional.empty());
		given(userRepository.findByIdForUpdate(3L))
			.willReturn(Optional.of(new User("admin1", "a@test.ac.kr", "hash", Role.ADMIN, UserStatus.ACTIVE)));

		for (Long id : List.of(9L, 3L)) {
			assertThatThrownBy(() -> adminStudentService.setRestriction(id, NOW.plusDays(1)))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
			assertThatThrownBy(() -> adminStudentService.releaseRestriction(id))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
		}
	}

	// ── 제한 해제 (AC2·3) ───────────────────────────────────────

	@Test
	@DisplayName("AC2: 해제하면 release() 로 제한이 풀리고 노쇼 카운터가 0이 된다")
	void releasesRestriction() {
		User user = restrictedStudent("20260001");
		given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));

		AdminStudentResponse result = adminStudentService.releaseRestriction(1L);

		assertThat(user.getRestrictedUntil()).isNull();
		assertThat(user.getNoShowCount()).isZero();
		assertThat(result.restricted()).isFalse();
		assertThat(result.noShowCount()).isZero();
	}

	@Test
	@DisplayName("AC3: 제한 상태가 아닌 학생(제한 없음·해제 시각 지남)의 해제 요청은 400 으로 거부한다")
	void rejectsReleasingUnrestricted() {
		User never = student("20260001");
		never.addNoShow(NOW, 3, 3);
		User expired = student("20260002");
		expired.setManualRestriction(NOW.minusMinutes(1));
		given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(never));
		given(userRepository.findByIdForUpdate(2L)).willReturn(Optional.of(expired));

		for (Long id : List.of(1L, 2L)) {
			assertThatThrownBy(() -> adminStudentService.releaseRestriction(id))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_RESTRICTED);
					assertThat(e.getErrorCode().status().value()).isEqualTo(400);
				});
		}
		// 거부되면 노쇼 카운터도 그대로다
		assertThat(never.getNoShowCount()).isEqualTo(1);
	}

	// ── 노쇼 초기화 (AC4) ───────────────────────────────────────

	@Test
	@DisplayName("AC4: 노쇼 초기화는 카운터만 0으로 만들고 이용 제한은 유지한다")
	void resetsNoShowCount() {
		User user = restrictedStudent("20260001");
		given(userRepository.findByIdForUpdate(1L)).willReturn(Optional.of(user));

		AdminStudentResponse result = adminStudentService.resetNoShowCount(1L);

		assertThat(result.noShowCount()).isZero();
		assertThat(result.restricted()).isTrue();
	}

}
