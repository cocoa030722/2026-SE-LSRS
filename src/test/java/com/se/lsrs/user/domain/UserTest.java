package com.se.lsrs.user.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 노쇼 반영·이용 제한 전환/해제 (US-11, US-13) 단위 테스트. 시각은 고정값을 넘긴다 (NFR 4.2). */
class UserTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

	private static final int THRESHOLD = 3;

	private static final int RESTRICTION_DAYS = 3;

	private User student;

	@BeforeEach
	void setUp() {
		student = new User("20260001", "s1@test.ac.kr", "hash", Role.STUDENT, UserStatus.ACTIVE);
	}

	@Test
	@DisplayName("AC1: 노쇼 1·2회는 카운터만 오르고 이용 제한되지 않는다")
	void belowThresholdDoesNotRestrict() {
		student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		assertThat(student.getNoShowCount()).isEqualTo(1);
		assertThat(student.getRestrictedUntil()).isNull();
		assertThat(student.isRestricted(NOW)).isFalse();

		student.addNoShow(NOW.plusDays(1), THRESHOLD, RESTRICTION_DAYS);
		assertThat(student.getNoShowCount()).isEqualTo(2);
		assertThat(student.getRestrictedUntil()).isNull();
		assertThat(student.isRestricted(NOW.plusDays(1))).isFalse();
	}

	@Test
	@DisplayName("AC2: 노쇼 3회째에 3일간 이용 제한된다 (해제 시각 = 3회째 시각 + 3일)")
	void reachingThresholdRestrictsForRestrictionDays() {
		student.addNoShow(NOW.minusDays(2), THRESHOLD, RESTRICTION_DAYS);
		student.addNoShow(NOW.minusDays(1), THRESHOLD, RESTRICTION_DAYS);
		student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);

		assertThat(student.getNoShowCount()).isEqualTo(3);
		assertThat(student.getRestrictedUntil()).isEqualTo(LocalDateTime.of(2026, 12, 4, 10, 0));
		assertThat(student.isRestricted(NOW)).isTrue();
		assertThat(student.isRestricted(NOW.plusDays(3).minusSeconds(1))).isTrue();
		assertThat(student.isRestricted(NOW.plusDays(3))).isFalse();
	}

	@Test
	@DisplayName("AC4: 정책 값(기준 횟수·제한 기간)만 바꾸면 동작이 바뀐다")
	void followsPolicyValues() {
		student.addNoShow(NOW, 1, 7);

		assertThat(student.getRestrictedUntil()).isEqualTo(NOW.plusDays(7));
	}

	@Test
	@DisplayName("AC2: release() 는 제한을 풀고 노쇼 카운터를 0으로 되돌린다")
	void releaseClearsRestrictionAndCount() {
		for (int i = 0; i < THRESHOLD; i++) {
			student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		}

		student.release();

		assertThat(student.getRestrictedUntil()).isNull();
		assertThat(student.getNoShowCount()).isZero();
		assertThat(student.isRestricted(NOW)).isFalse();
	}

	@Test
	@DisplayName("US-13 AC4: 노쇼 초기화는 카운터만 0으로 만들고 제한은 유지한다")
	void resetNoShowCountKeepsRestriction() {
		for (int i = 0; i < THRESHOLD; i++) {
			student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		}

		student.resetNoShowCount();

		assertThat(student.getNoShowCount()).isZero();
		assertThat(student.isRestricted(NOW)).isTrue();
	}

	@Test
	@DisplayName("US-13 AC2: 관리자 수동 제한은 지정한 해제 시각까지 제한하고 카운터는 건드리지 않는다")
	void manualRestriction() {
		student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		LocalDateTime until = NOW.plusDays(10);

		student.setManualRestriction(until);

		assertThat(student.getRestrictedUntil()).isEqualTo(until);
		assertThat(student.getNoShowCount()).isEqualTo(1);
		assertThat(student.isRestricted(NOW.plusDays(9))).isTrue();
	}

	@Test
	@DisplayName("US-13·14 연동: 기준 도달 노쇼가 관리자가 더 길게 설정한 수동 제한을 줄이지 않는다")
	void noShowDoesNotShortenLongerManualRestriction() {
		student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		LocalDateTime manualUntil = NOW.plusDays(30);
		student.setManualRestriction(manualUntil);

		student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);

		assertThat(student.getNoShowCount()).isEqualTo(3);
		assertThat(student.getRestrictedUntil()).isEqualTo(manualUntil);
	}

	@Test
	@DisplayName("AC2: 제한 중 노쇼가 또 나면 해제 시각을 그 시각 + 3일로 늘린다")
	void noShowWhileRestrictedExtends() {
		for (int i = 0; i < THRESHOLD; i++) {
			student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		}

		student.addNoShow(NOW.plusDays(1), THRESHOLD, RESTRICTION_DAYS);

		assertThat(student.getRestrictedUntil()).isEqualTo(NOW.plusDays(4));
	}

	@Test
	@DisplayName("AC2: 제한 기간이 끝나면 releaseIfExpired() 가 제한을 풀고 노쇼 카운터를 0으로 만든다")
	void releaseIfExpiredAfterRestrictionEnds() {
		for (int i = 0; i < THRESHOLD; i++) {
			student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		}
		LocalDateTime until = NOW.plusDays(RESTRICTION_DAYS);

		assertThat(student.releaseIfExpired(until.minusSeconds(1))).isFalse();
		assertThat(student.getNoShowCount()).isEqualTo(3);

		assertThat(student.releaseIfExpired(until)).isTrue();
		assertThat(student.getRestrictedUntil()).isNull();
		assertThat(student.getNoShowCount()).isZero();
		// 제한이 없는 학생은 바꾸지 않는다
		assertThat(student.releaseIfExpired(until)).isFalse();
	}

	@Test
	@DisplayName("AC2: 자동 해제 전에 노쇼가 나도, 끝난 제한의 카운터를 이어 세지 않아 바로 다시 제한되지 않는다")
	void noShowAfterExpiredRestrictionStartsFromZero() {
		for (int i = 0; i < THRESHOLD; i++) {
			student.addNoShow(NOW, THRESHOLD, RESTRICTION_DAYS);
		}
		LocalDateTime afterExpiry = NOW.plusDays(RESTRICTION_DAYS).plusHours(1);

		student.addNoShow(afterExpiry, THRESHOLD, RESTRICTION_DAYS);

		assertThat(student.getNoShowCount()).isEqualTo(1);
		assertThat(student.getRestrictedUntil()).isNull();
		assertThat(student.isRestricted(afterExpiry)).isFalse();
	}

}
