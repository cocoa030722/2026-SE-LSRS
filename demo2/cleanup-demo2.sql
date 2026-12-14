-- =====================================================================
-- Sprint 2 데모 데이터 정리 (데모가 끝난 뒤 실행)
-- seed-demo2.sql 이 넣은 데이터와 데모 중 생긴 데이터를 모두 지우고,
-- 앱을 처음 실행한 직후 상태(빈 테이블 + 정책 기본값)로 되돌린다. 테이블 구조는 남긴다.
-- 리허설 사이에 Seed 상태로 되돌릴 때는 이 파일이 아니라 seed-demo2.sql 을 실행한다.
-- =====================================================================
DELETE FROM reservation;
DELETE FROM exam_period;
DELETE FROM verification_tokens;
DELETE FROM password_reset_tokens;
DELETE FROM refresh_tokens;
DELETE FROM users;
DELETE FROM seat;
ALTER TABLE reservation AUTO_INCREMENT = 1;
ALTER TABLE exam_period AUTO_INCREMENT = 1;
ALTER TABLE verification_tokens AUTO_INCREMENT = 1;
ALTER TABLE password_reset_tokens AUTO_INCREMENT = 1;
ALTER TABLE refresh_tokens AUTO_INCREMENT = 1;
ALTER TABLE users AUTO_INCREMENT = 1;
ALTER TABLE seat AUTO_INCREMENT = 1;

UPDATE policy_setting SET policy_value = '7',  updated_at = NOW() WHERE policy_key = 'NORMAL_DAYS';
UPDATE policy_setting SET policy_value = '4',  updated_at = NOW() WHERE policy_key = 'NORMAL_MAX_HOURS';
UPDATE policy_setting SET policy_value = '1',  updated_at = NOW() WHERE policy_key = 'EXAM_DAYS';
UPDATE policy_setting SET policy_value = '3',  updated_at = NOW() WHERE policy_key = 'EXAM_MAX_HOURS';
UPDATE policy_setting SET policy_value = '15', updated_at = NOW() WHERE policy_key = 'CHECKIN_WINDOW_MIN';
UPDATE policy_setting SET policy_value = '3',  updated_at = NOW() WHERE policy_key = 'NOSHOW_THRESHOLD';
UPDATE policy_setting SET policy_value = '3',  updated_at = NOW() WHERE policy_key = 'RESTRICTION_DAYS';
UPDATE policy_setting SET policy_value = '5',  updated_at = NOW() WHERE policy_key = 'OPEN_HOUR';
UPDATE policy_setting SET policy_value = '24', updated_at = NOW() WHERE policy_key = 'CLOSE_HOUR';

SELECT
  (SELECT COUNT(*) FROM reservation) AS reservation,
  (SELECT COUNT(*) FROM users)       AS users,
  (SELECT COUNT(*) FROM seat)        AS seat,
  (SELECT COUNT(*) FROM policy_setting) AS policy_setting;
