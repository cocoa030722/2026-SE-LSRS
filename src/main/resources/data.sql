-- 정책 파라미터 기본값 (명세서 FR-A-20, FR-C-02 / 설계서 3장 PolicySetting).
-- 이미 있는 키는 덮어쓰지 않고 조용히 건너뛴다(관리자가 바꾼 값을 유지). 값 변경은 PUT /api/admin/policies/{key} 또는 DB에서 한다.
-- 운영 시간(OPEN_HOUR·CLOSE_HOUR)은 중앙도서관 운영 시간 05:00 ~ 24:00 이다.
INSERT IGNORE INTO policy_setting (policy_key, policy_value, updated_at) VALUES
  ('NORMAL_DAYS', '7', NOW()),
  ('NORMAL_MAX_HOURS', '4', NOW()),
  ('EXAM_DAYS', '1', NOW()),
  ('EXAM_MAX_HOURS', '3', NOW()),
  ('CHECKIN_WINDOW_MIN', '15', NOW()),
  ('NOSHOW_THRESHOLD', '3', NOW()),
  ('RESTRICTION_DAYS', '3', NOW()),
  ('OPEN_HOUR', '5', NOW()),
  ('CLOSE_HOUR', '24', NOW());

-- 예약 취소 사유 열을 문자열로 맞춘다 (Reservation.cancelReason). Sprint 1 에 만든 DB 는 이 열이 ENUM(학생 사유 4개)이라
-- Sprint 2 의 관리자 강제 취소 사유(US-14)를 저장하지 못한다. ddl-auto=update 는 기존 열을 고치지 않으므로 여기서 바꾼다.
-- 이미 VARCHAR(30) 이면 바뀌는 것이 없다. 기존 값은 그대로 남는다.
ALTER TABLE reservation MODIFY COLUMN cancel_reason VARCHAR(30) NULL;
