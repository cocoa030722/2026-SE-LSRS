package com.se.lsrs.user.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.se.lsrs.common.error.BusinessException;
import com.se.lsrs.common.error.ErrorCode;
import com.se.lsrs.reservation.domain.Reservation;
import com.se.lsrs.reservation.repository.ReservationRepository;
import com.se.lsrs.user.domain.Role;
import com.se.lsrs.user.domain.User;
import com.se.lsrs.user.domain.UserStatus;
import com.se.lsrs.user.dto.AdminStudentResponse;
import com.se.lsrs.user.repository.UserRepository;

/**
 * 학생 검색 및 이용 제한 관리 (US-13, FR-A-10·11·21).
 *
 * 규칙 (설계서 3장 Business Rules):
 * - 해제는 User.release() 로만 한다(제한 해제 + 노쇼 카운터 0). 스케줄러 자동 해제와 같은 메서드를 쓴다 (AC2).
 * - 노쇼 초기화는 카운터만 0으로 만든다 (AC4).
 * - 과거 해제일, 없는 학생, 제한 상태가 아닌 학생의 해제는 거부한다 (AC3).
 *
 * 변경은 학생 행을 비관적 잠금한 뒤 한다. 노쇼 반영(예약 행 → User)과 같은 행을 다루지만 User 만 잠그므로 교착이 없다.
 */
@Service
@Transactional(readOnly = true)
public class AdminStudentService {

	private final UserRepository userRepository;

	private final ReservationRepository reservationRepository;

	private final Clock clock;

	public AdminStudentService(UserRepository userRepository, ReservationRepository reservationRepository,
			Clock clock) {
		this.userRepository = userRepository;
		this.reservationRepository = reservationRepository;
		this.clock = clock;
	}

	/**
	 * 학생 검색 (AC1). 학번은 일치하는 학생, 좌석 번호는 now 시점에 그 좌석을 예약·이용 중인 학생을 찾는다.
	 * 둘 다 주면 두 조건을 모두 만족하는 학생, 둘 다 비면 탈퇴하지 않은 학생 전체다. 결과가 없으면 빈 목록이다.
	 */
	public List<AdminStudentResponse> search(String studentNo, String seatNo) {
		LocalDateTime now = LocalDateTime.now(clock);
		String loginId = blankToNull(studentNo);
		String seat = blankToNull(seatNo);

		List<User> students;
		if (seat == null) {
			students = userRepository.searchStudents(loginId);
		}
		else {
			students = reservationRepository.findInProgressBySeatNo(seat, now)
				.stream()
				.map(Reservation::getUser)
				.filter(AdminStudentService::isManagedStudent)
				.filter(user -> loginId == null || loginId.equals(user.getLoginId()))
				.distinct()
				.toList();
		}
		return toResponses(students, now);
	}

	/**
	 * 이용 제한 수동 설정 (AC2). 해제 시각까지 예약할 수 없다 (US-06 AC3).
	 *
	 * @throws BusinessException INVALID_INPUT(400, 해제 시각이 현재 이전), USER_NOT_FOUND(404)
	 */
	@Transactional
	public AdminStudentResponse setRestriction(Long studentId, LocalDateTime until) {
		LocalDateTime now = LocalDateTime.now(clock);
		if (!until.isAfter(now)) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "해제일은 현재 시각 이후여야 합니다.");
		}
		User student = lockStudent(studentId);
		student.setManualRestriction(until);
		return toResponse(student, now);
	}

	/**
	 * 이용 제한 수동 해제 (AC2). release() 로 제한을 풀고 노쇼 카운터를 0으로 만든다. 즉시 다시 예약할 수 있다.
	 *
	 * @throws BusinessException USER_NOT_RESTRICTED(400, 제한 상태가 아님), USER_NOT_FOUND(404)
	 */
	@Transactional
	public AdminStudentResponse releaseRestriction(Long studentId) {
		LocalDateTime now = LocalDateTime.now(clock);
		User student = lockStudent(studentId);
		if (!student.isRestricted(now)) {
			throw new BusinessException(ErrorCode.USER_NOT_RESTRICTED);
		}
		student.release();
		return toResponse(student, now);
	}

	/**
	 * 노쇼 이력 초기화 (AC4). 카운터만 0으로 만들고 이용 제한은 그대로 둔다.
	 *
	 * @throws BusinessException USER_NOT_FOUND(404)
	 */
	@Transactional
	public AdminStudentResponse resetNoShowCount(Long studentId) {
		User student = lockStudent(studentId);
		student.resetNoShowCount();
		return toResponse(student, LocalDateTime.now(clock));
	}

	/** 탈퇴하지 않은 학생 행을 잠근다. 관리자·탈퇴 계정은 없는 학생으로 본다 (AC3). */
	private User lockStudent(Long studentId) {
		return userRepository.findByIdForUpdate(studentId)
			.filter(AdminStudentService::isManagedStudent)
			.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND, "학생을 찾을 수 없습니다."));
	}

	private static boolean isManagedStudent(User user) {
		return user.getRole() == Role.STUDENT && user.getStatus() != UserStatus.WITHDRAWN;
	}

	private AdminStudentResponse toResponse(User student, LocalDateTime now) {
		return toResponses(List.of(student), now).get(0);
	}

	/** 학생들의 진행 중 예약을 한 번에 조회해 붙인다 (학생별 조회 없음) */
	private List<AdminStudentResponse> toResponses(List<User> students, LocalDateTime now) {
		if (students.isEmpty()) {
			return List.of();
		}
		List<Long> ids = students.stream().map(User::getUserId).toList();
		Map<Long, List<Reservation>> reservationsByUser = reservationRepository.findActiveByUserIds(ids, now)
			.stream()
			.collect(Collectors.groupingBy(r -> r.getUser().getUserId()));
		return students.stream()
			.map(user -> AdminStudentResponse.of(user, now,
					reservationsByUser.getOrDefault(user.getUserId(), List.of())))
			.toList();
	}

	private static String blankToNull(String value) {
		return (value == null || value.isBlank()) ? null : value.trim();
	}

}
