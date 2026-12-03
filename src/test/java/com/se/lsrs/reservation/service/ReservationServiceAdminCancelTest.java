package com.se.lsrs.reservation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.se.lsrs.common.auth.CurrentUserProvider;
import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.policy.service.PolicyService;
import com.se.lsrs.reservation.domain.CancelReason;
import com.se.lsrs.reservation.domain.CanceledBy;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.domain.ReservationStatus;
import com.se.lsrs.reservation.dto.AdminCancelResponse;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.seat.domain.Seat;
import com.se.lsrs.seat.repository.SeatRepository;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.repository.UserRepository;

/** 관리자 강제 취소 (US-14) 단위 테스트 */
@ExtendWith(MockitoExtension.class)
class ReservationServiceAdminCancelTest {

	private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

	private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

	@Mock
	private ReservationRepository reservationRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private SeatRepository seatRepository;

	@Mock
	private PolicyService policyService;

	@Mock
	private CurrentUserProvider currentUserProvider;

	private ReservationService reservationService;

	@BeforeEach
	void setUp() {
		reservationService = new ReservationService(reservationRepository, userRepository, seatRepository, policyService,
				currentUserProvider, CLOCK);
	}

	private static Reservation reservation(ReservationStatus status, CancelReason reason, boolean penalty) {
		Seat seat = mock(Seat.class);
		lenient().when(seat.getSeatNo()).thenReturn("A-01");
		User user = mock(User.class);
		lenient().when(user.getLoginId()).thenReturn("20260001");
		Reservation reservation = mock(Reservation.class);
		lenient().when(reservation.getReservationId()).thenReturn(1L);
		lenient().when(reservation.getSeat()).thenReturn(seat);
		lenient().when(reservation.getUser()).thenReturn(user);
		lenient().when(reservation.getStatus()).thenReturn(status);
		lenient().when(reservation.getStartAt()).thenReturn(NOW.plusHours(3));
		lenient().when(reservation.getEndAt()).thenReturn(NOW.plusHours(5));
		lenient().when(reservation.getCancelReason()).thenReturn(reason);
		lenient().when(reservation.getCanceledBy()).thenReturn(reason == null ? null : CanceledBy.ADMIN);
		lenient().when(reservation.isPenaltyApplied()).thenReturn(penalty);
		return reservation;
	}

	@Test
	@DisplayName("AC1: RESERVED 예약은 관리자 사유로 취소되고 취소 주체·사유가 기록된다")
	void cancelsReservedReservation() {
		Reservation before = reservation(ReservationStatus.RESERVED, null, false);
		Reservation after = reservation(ReservationStatus.CANCELLED, CancelReason.FACILITY_INSPECTION, false);
		given(reservationRepository.findById(1L)).willReturn(Optional.of(before), Optional.of(after));
		given(reservationRepository.cancelByAdmin(1L, CancelReason.FACILITY_INSPECTION, false)).willReturn(1);

		AdminCancelResponse result = reservationService.cancelByAdmin(1L, CancelReason.FACILITY_INSPECTION, false);

		assertThat(result.status()).isEqualTo(ReservationStatus.CANCELLED);
		assertThat(result.cancelReason()).isEqualTo(CancelReason.FACILITY_INSPECTION);
		assertThat(result.canceledBy()).isEqualTo(CanceledBy.ADMIN);
		assertThat(result.studentNo()).isEqualTo("20260001");
		assertThat(result.penaltyApplied()).isFalse();
	}

	@Test
	@DisplayName("AC3: 패널티 '부여'를 고르면 penaltyApplied=true 가 기록되고 학생에게 노쇼 1회가 반영된다 (US-11)")
	void recordsPenaltyAndAddsNoShow() {
		Reservation before = reservation(ReservationStatus.RESERVED, null, false);
		given(before.getUser().getUserId()).willReturn(7L);
		Reservation after = reservation(ReservationStatus.CANCELLED, CancelReason.RULE_VIOLATION, true);
		given(reservationRepository.findById(1L)).willReturn(Optional.of(before), Optional.of(after));
		given(reservationRepository.cancelByAdmin(1L, CancelReason.RULE_VIOLATION, true)).willReturn(1);
		User student = mock(User.class);
		given(userRepository.findByIdForUpdate(7L)).willReturn(Optional.of(student));
		given(policyService.noShowThreshold()).willReturn(3);
		given(policyService.restrictionDays()).willReturn(3);

		AdminCancelResponse result = reservationService.cancelByAdmin(1L, CancelReason.RULE_VIOLATION, true);

		verify(reservationRepository).cancelByAdmin(1L, CancelReason.RULE_VIOLATION, true);
		verify(student).addNoShow(NOW, 3, 3);
		assertThat(result.penaltyApplied()).isTrue();
	}

	@Test
	@DisplayName("AC3: 패널티 '부여 안 함'이면 학생의 노쇼는 바뀌지 않는다")
	void noPenaltyKeepsNoShow() {
		Reservation before = reservation(ReservationStatus.RESERVED, null, false);
		Reservation after = reservation(ReservationStatus.CANCELLED, CancelReason.OTHER, false);
		given(reservationRepository.findById(1L)).willReturn(Optional.of(before), Optional.of(after));
		given(reservationRepository.cancelByAdmin(1L, CancelReason.OTHER, false)).willReturn(1);

		reservationService.cancelByAdmin(1L, CancelReason.OTHER, false);

		verifyNoInteractions(userRepository);
	}

	@ParameterizedTest
	@EnumSource(value = CancelReason.class, names = { "SCHEDULE_CHANGE", "SEAT_CHANGE", "TIME_CHANGE" })
	@DisplayName("AC2: 학생 사유로는 강제 취소하지 않는다")
	void rejectsStudentReason(CancelReason reason) {
		assertThatThrownBy(() -> reservationService.cancelByAdmin(1L, reason, false))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_CANCEL_REASON));
		verifyNoInteractions(reservationRepository);
	}

	@Test
	@DisplayName("AC4: 존재하지 않는 예약은 404")
	void rejectsMissingReservation() {
		given(reservationRepository.findById(9L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> reservationService.cancelByAdmin(9L, CancelReason.OTHER, false))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_NOT_FOUND));
	}

	@ParameterizedTest
	@EnumSource(value = ReservationStatus.class, names = { "CANCELLED", "CHECKED_IN", "AUTO_CANCELLED" })
	@DisplayName("AC4: 이미 종결된 예약은 409 이고 UPDATE 하지 않는다")
	void rejectsClosedReservation(ReservationStatus status) {
		Reservation closed = reservation(status, null, false);
		given(reservationRepository.findById(1L)).willReturn(Optional.of(closed));

		assertThatThrownBy(() -> reservationService.cancelByAdmin(1L, CancelReason.OTHER, false))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_NOT_CANCELLABLE));
		verify(reservationRepository, never()).cancelByAdmin(anyLong(), any(), anyBoolean());
	}

	@Test
	@DisplayName("검사 뒤 다른 처리(체크인·자동 취소)가 먼저 반영되면 409")
	void rejectsWhenConditionalUpdateMisses() {
		Reservation reserved = reservation(ReservationStatus.RESERVED, null, false);
		given(reservationRepository.findById(1L)).willReturn(Optional.of(reserved));
		given(reservationRepository.cancelByAdmin(1L, CancelReason.OTHER, false)).willReturn(0);

		assertThatThrownBy(() -> reservationService.cancelByAdmin(1L, CancelReason.OTHER, false))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_NOT_CANCELLABLE));
	}

	@ParameterizedTest
	@EnumSource(value = CancelReason.class, names = { "FACILITY_INSPECTION", "RULE_VIOLATION", "SYSTEM_CORRECTION" })
	@DisplayName("US-08: 학생 직접 취소는 관리자 사유를 받지 않는다")
	void studentCannotUseAdminReason(CancelReason reason) {
		assertThatThrownBy(() -> reservationService.cancelByStudent(1L, reason))
			.isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_CANCEL_REASON));
		verifyNoInteractions(reservationRepository);
	}

}
