-- US-14·15·16 통합 테스트 데이터. 현재 시각은 2026-12-01 10:00 으로 고정한다.
-- 사용자: 1·2 학생, 3 관리자(유일), 4 탈퇴 / 좌석 2개 / 예약 4건
INSERT INTO users (user_id, login_id, email, password_hash, role, status, no_show_count, restricted_until, token_version) VALUES
  (1, '20260001', 's1@test.ac.kr', 'hash', 'STUDENT', 'ACTIVE', 0, NULL, 0),
  (2, '20260002', 's2@test.ac.kr', 'hash', 'STUDENT', 'ACTIVE', 0, NULL, 0),
  (3, 'admin1', 'admin1@test.ac.kr', 'hash', 'ADMIN', 'ACTIVE', 0, NULL, 0),
  (4, 'WITHDRAWN_4', 'WITHDRAWN_4@deleted.com', 'hash', 'STUDENT', 'WITHDRAWN', 0, NULL, 1);

INSERT INTO seat (seat_id, seat_no, zone, grid_row, grid_col, active) VALUES
  (1, 'A-01', 'A', 1, 1, TRUE),
  (2, 'A-02', 'A', 1, 2, TRUE);

INSERT INTO reservation (reservation_id, user_id, seat_id, start_at, end_at, status, checked_in_at, cancel_reason, canceled_by, penalty_applied, created_at) VALUES
  -- 강제 취소 대상 (US-14)
  (20, 1, 1, '2026-12-02 13:00:00', '2026-12-02 15:00:00', 'RESERVED', NULL, NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- 통계 대상 체크인 예약 (US-15): 11-30 10~12시, 12-01 09~11시
  (21, 2, 2, '2026-11-30 10:00:00', '2026-11-30 12:00:00', 'CHECKED_IN', '2026-11-30 10:05:00', NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  (22, 1, 1, '2026-12-01 09:00:00', '2026-12-01 11:00:00', 'CHECKED_IN', '2026-12-01 09:03:00', NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- 취소된 예약은 통계에서 빠진다
  (23, 2, 1, '2026-11-30 13:00:00', '2026-11-30 15:00:00', 'CANCELLED', NULL, 'OTHER', 'STUDENT', FALSE, '2026-11-28 10:00:00');
