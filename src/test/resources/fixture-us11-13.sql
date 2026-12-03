-- US-11·12·13 통합 테스트 데이터. 현재 시각은 2026-12-01 10:00 으로 고정한다. 체크인 가능 시간은 data.sql 기본값 15분.
-- 사용자: 1 학생(제한 중, 노쇼 3), 2 학생(노쇼 2), 3 관리자, 4 탈퇴, 5 학생(제한 기간 지남)
INSERT INTO users (user_id, login_id, email, password_hash, role, status, no_show_count, restricted_until, token_version) VALUES
  (1, '20260011', 's11@test.ac.kr', 'hash', 'STUDENT', 'ACTIVE', 3, '2026-12-03 10:00:00', 0),
  (2, '20260012', 's12@test.ac.kr', 'hash', 'STUDENT', 'ACTIVE', 2, NULL, 0),
  (3, 'admin1', 'admin1@test.ac.kr', 'hash', 'ADMIN', 'ACTIVE', 0, NULL, 0),
  (4, 'WITHDRAWN_4', 'WITHDRAWN_4@deleted.com', 'hash', 'STUDENT', 'WITHDRAWN', 0, NULL, 1),
  (5, '20260015', 's15@test.ac.kr', 'hash', 'STUDENT', 'ACTIVE', 0, '2026-11-30 10:00:00', 0);

-- 활성 좌석 4개 + 비활성 좌석 1개
INSERT INTO seat (seat_id, seat_no, zone, grid_row, grid_col, active) VALUES
  (1, 'A-01', 'A', 1, 1, TRUE),
  (2, 'A-02', 'A', 1, 2, TRUE),
  (3, 'A-03', 'A', 1, 3, TRUE),
  (4, 'B-01', 'B', 2, 1, TRUE),
  (5, 'B-02', 'B', 2, 2, FALSE);

INSERT INTO reservation (reservation_id, user_id, seat_id, start_at, end_at, status, checked_in_at, cancel_reason, canceled_by, penalty_applied, created_at) VALUES
  -- A-01 사용 중 (CHECKED_IN, 지금에 걸침)
  (30, 2, 1, '2026-12-01 09:00:00', '2026-12-01 11:00:00', 'CHECKED_IN', '2026-12-01 09:02:00', NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- A-02 체크인 대기 (RESERVED, 시작 09:50 ≥ 09:45)
  (31, 5, 2, '2026-12-01 09:50:00', '2026-12-01 11:50:00', 'RESERVED', NULL, NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- A-03 체크인 가능 시간 지남 (RESERVED, 시작 09:30 < 09:45) → 빈 좌석
  (32, 1, 3, '2026-12-01 09:30:00', '2026-12-01 11:30:00', 'RESERVED', NULL, NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- B-01 미래 예약 → 빈 좌석. 학생 2의 진행 중 예약 목록에는 들어간다
  (33, 2, 4, '2026-12-01 12:00:00', '2026-12-01 14:00:00', 'RESERVED', NULL, NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- 비활성 좌석 B-02 의 예약 → 대시보드에서 빠진다
  (34, 5, 5, '2026-12-01 09:00:00', '2026-12-01 11:00:00', 'CHECKED_IN', '2026-12-01 09:01:00', NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  -- 끝난 예약·취소된 예약 → 어디에도 안 잡힌다
  (35, 1, 4, '2026-12-01 08:00:00', '2026-12-01 09:00:00', 'CHECKED_IN', '2026-12-01 08:03:00', NULL, NULL, FALSE, '2026-11-28 10:00:00'),
  (36, 2, 4, '2026-12-01 09:00:00', '2026-12-01 11:00:00', 'CANCELLED', NULL, 'OTHER', 'STUDENT', FALSE, '2026-11-28 10:00:00');
