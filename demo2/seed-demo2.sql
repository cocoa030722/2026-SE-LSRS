-- =====================================================================
-- Sprint 2 시연용 Seed 데이터. 여러 번 실행해도 같은 모양으로 초기화된다.
--
-- 시연 시각은 '오늘 14:05'로 고정한다. 백엔드는 demo2\start-backend.ps1 로 켜서 서버 시각을 같은 값에 멈춘다
-- (DEMO_FIXED_TIME=14:05). 그래서 Seed 를 언제 실행하든, 시연이 몇 시에 시작하든 같은 장면이 나온다.
--   조건: Seed 와 백엔드 시작이 같은 날이어야 한다 (날짜는 '오늘'). 날짜가 바뀌면 백엔드를 다시 켜고 Seed 를 다시 실행한다.
--
-- 지우는 것: 예약, 시험 기간, 인증·재설정·Refresh 토큰, 계정, 좌석 (데모 DB 에서만 실행할 것)
-- 되돌리는 것: 정책 파라미터 9개를 data.sql 기본값으로
-- 모든 계정 비밀번호: Passw0rd!
-- =====================================================================
SET @pw  = '$2a$10$YSvMNgV/M66S8QEvip0JF.B8tlkDS05oDooLjPyHlNrmbgrB5rQOW';
SET @day = CAST(CURDATE() AS DATETIME);                 -- 오늘 0시
SET @now = @day + INTERVAL 14 HOUR + INTERVAL 5 MINUTE; -- 시연 시각 14:05 (start-backend.ps1 의 DEMO_FIXED_TIME 과 같아야 한다)
SET @hr  = @day + INTERVAL 14 HOUR;                     -- 시연 시각의 정시
SET @tmr = @day + INTERVAL 1 DAY;                       -- 내일 0시

-- FK 순서: 예약 → 시험 기간 → 토큰 → 계정 → 좌석
DELETE FROM reservation;
DELETE FROM exam_period;
DELETE FROM verification_tokens;
DELETE FROM password_reset_tokens;
DELETE FROM refresh_tokens;
DELETE FROM users;
DELETE FROM seat;
ALTER TABLE reservation AUTO_INCREMENT = 1;
ALTER TABLE exam_period AUTO_INCREMENT = 1;
ALTER TABLE users AUTO_INCREMENT = 1;
ALTER TABLE seat AUTO_INCREMENT = 1;

-- 정책 파라미터 기본값 (src/main/resources/data.sql 과 같은 값. US-07·11 시연에서 바꾼 값 원복)
UPDATE policy_setting SET policy_value = '7',  updated_at = NOW() WHERE policy_key = 'NORMAL_DAYS';
UPDATE policy_setting SET policy_value = '4',  updated_at = NOW() WHERE policy_key = 'NORMAL_MAX_HOURS';
UPDATE policy_setting SET policy_value = '1',  updated_at = NOW() WHERE policy_key = 'EXAM_DAYS';
UPDATE policy_setting SET policy_value = '3',  updated_at = NOW() WHERE policy_key = 'EXAM_MAX_HOURS';
UPDATE policy_setting SET policy_value = '15', updated_at = NOW() WHERE policy_key = 'CHECKIN_WINDOW_MIN';
UPDATE policy_setting SET policy_value = '3',  updated_at = NOW() WHERE policy_key = 'NOSHOW_THRESHOLD';
UPDATE policy_setting SET policy_value = '3',  updated_at = NOW() WHERE policy_key = 'RESTRICTION_DAYS';
UPDATE policy_setting SET policy_value = '5',  updated_at = NOW() WHERE policy_key = 'OPEN_HOUR';
UPDATE policy_setting SET policy_value = '24', updated_at = NOW() WHERE policy_key = 'CLOSE_HOUR';

-- 좌석 20석: 4행 × 5열 (A-01=1 … A-05=5, B-01=6 … B-05=10, C-01=11 … C-05=15, D-01=16 … D-05=20)
INSERT INTO seat (seat_no, zone, grid_row, grid_col, active) VALUES
 ('A-01','A',1,1,1),('A-02','A',1,2,1),('A-03','A',1,3,1),('A-04','A',1,4,1),('A-05','A',1,5,1),
 ('B-01','B',2,1,1),('B-02','B',2,2,1),('B-03','B',2,3,1),('B-04','B',2,4,1),('B-05','B',2,5,1),
 ('C-01','C',3,1,1),('C-02','C',3,2,1),('C-03','C',3,3,1),('C-04','C',3,4,1),('C-05','C',3,5,1),
 ('D-01','D',4,1,1),('D-02','D',4,2,1),('D-03','D',4,3,1),('D-04','D',4,4,1),('D-05','D',4,5,1);

-- 계정 (user_id 1~12). 역할은 README 의 계정표를 본다.
INSERT INTO users (login_id, email, password_hash, role, status, no_show_count, restricted_until, token_version) VALUES
 ('admin',    'admin@univ.ac.kr',     @pw, 'ADMIN',   'ACTIVE', 0, NULL, 1),                          -- 1  관리자 (US-12~16)
 ('admin2',   'admin2@univ.ac.kr',    @pw, 'ADMIN',   'ACTIVE', 0, NULL, 1),                          -- 2  관리자2 (US-16 회수 대상)
 ('20260001', 'student1@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 0, NULL, 1),                          -- 3  학생A: QR 체크인 (US-09)
 ('20260002', 'student2@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 0, NULL, 1),                          -- 4  학생B: 사용 중 + 내일 예약(강제 취소 대상, US-14)
 ('20260003', 'student3@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 2, NULL, 1),                          -- 5  학생C: 노쇼 2회 + 미체크인 예약 → 3회·이용 제한 (US-10·11)
 ('20260004', 'student4@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 0, NULL, 1),                          -- 6  학생D: 노쇼 0회 + 미체크인 예약 → 1회 (US-10·11 AC1)
 ('20260005', 'student5@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 3, @now - INTERVAL 1 MINUTE, 1),      -- 7  학생E: 제한 기간 끝남 → 자동 해제, 노쇼 0 (US-11 AC2)
 ('20260006', 'student6@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 3, @tmr + INTERVAL 2 DAY + INTERVAL 9 HOUR, 1), -- 8 학생F: 이용 제한 중 → 관리자 해제 (US-13 AC2)
 ('20260007', 'student7@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 2, NULL, 1),                          -- 9  학생G: 사용 중 + 노쇼 2회 → 노쇼 초기화 (US-13 AC4)
 ('20260008', 'student8@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 0, NULL, 1),                          -- 10 학생H: 비밀번호 변경·재설정 (US-03)
 ('20260009', 'student9@univ.ac.kr',  @pw, 'STUDENT', 'ACTIVE', 0, NULL, 1),                          -- 11 학생I: 사용 중 + 관리자 권한 부여 대상 (US-16)
 ('20260010', 'student10@univ.ac.kr', @pw, 'STUDENT', 'ACTIVE', 0, NULL, 1);                          -- 12 학생J: 체크인 대기

-- ---------------------------------------------------------------------
-- 지금 시점의 예약 (US-09·10·12·13·14)
-- ---------------------------------------------------------------------
INSERT INTO reservation (user_id, seat_id, start_at, end_at, status, cancel_reason, canceled_by, checked_in_at, penalty_applied, created_at) VALUES
 -- 체크인 대기 2건: 시작 ≤ 지금 ≤ 시작+15분 → 대시보드 '체크인 대기' (US-12 AC2), 학생A 는 QR 체크인 시연 (US-09 AC2)
 (3,  1, @now - INTERVAL 2 MINUTE, @now - INTERVAL 2 MINUTE + INTERVAL 2 HOUR, 'RESERVED', NULL, NULL, NULL, 0, @day),
 (12, 13, @now - INTERVAL 5 MINUTE, @now - INTERVAL 5 MINUTE + INTERVAL 2 HOUR, 'RESERVED', NULL, NULL, NULL, 0, @day),
 -- 사용 중 4건 (CHECKED_IN, 지금에 걸침) → 대시보드 '사용 중', 좌석 조회 '사용 중' (US-12 AC1·2, US-05)
 (4,  3, @hr - INTERVAL 1 HOUR, @hr + INTERVAL 1 HOUR, 'CHECKED_IN', NULL, NULL, @hr - INTERVAL 1 HOUR + INTERVAL 4 MINUTE, 0, @day),
 (9, 11, @hr - INTERVAL 1 HOUR, @hr + INTERVAL 1 HOUR, 'CHECKED_IN', NULL, NULL, @hr - INTERVAL 1 HOUR + INTERVAL 2 MINUTE, 0, @day),
 (11, 17, @hr,                  @hr + INTERVAL 1 HOUR, 'CHECKED_IN', NULL, NULL, @hr + INTERVAL 1 MINUTE, 0, @day),
 (10, 5, @hr - INTERVAL 2 HOUR, @hr + INTERVAL 1 HOUR, 'CHECKED_IN', NULL, NULL, @hr - INTERVAL 2 HOUR + INTERVAL 7 MINUTE, 0, @day),
 -- 미체크인 2건: 20분 전에 시작했고 아직 RESERVED → 노쇼 스케줄러가 자동 취소 (US-10 AC1, US-11 AC1·2)
 (5,  7, @now - INTERVAL 20 MINUTE, @now - INTERVAL 20 MINUTE + INTERVAL 2 HOUR, 'RESERVED', NULL, NULL, NULL, 0, @day),
 (6,  8, @now - INTERVAL 20 MINUTE, @now - INTERVAL 20 MINUTE + INTERVAL 2 HOUR, 'RESERVED', NULL, NULL, NULL, 0, @day),
 -- 내일 예약: 학생A A-02 (시작 전 QR → 체크인 가능 시각 안내, US-09 AC3), 학생B B-01 (관리자 강제 취소, US-14)
 (3,  2, @tmr + INTERVAL 10 HOUR, @tmr + INTERVAL 12 HOUR, 'RESERVED', NULL, NULL, NULL, 0, @day),
 (4,  6, @tmr + INTERVAL 13 HOUR, @tmr + INTERVAL 15 HOUR, 'RESERVED', NULL, NULL, NULL, 0, @day),
 -- 학생A 의 지난 이력: 취소됨 1건, 노쇼 1건(자동 취소) (US-08 이력·필터, US-09 AC4 처리된 예약)
 (3,  9, @day - INTERVAL 2 DAY + INTERVAL 13 HOUR, @day - INTERVAL 2 DAY + INTERVAL 15 HOUR, 'CANCELLED', 'SCHEDULE_CHANGE', 'STUDENT', NULL, 0, @day - INTERVAL 3 DAY),
 (3, 10, @day - INTERVAL 1 DAY + INTERVAL 18 HOUR, @day - INTERVAL 1 DAY + INTERVAL 20 HOUR, 'AUTO_CANCELLED', NULL, 'SYSTEM', NULL, 1, @day - INTERVAL 2 DAY);

-- ---------------------------------------------------------------------
-- 지난 7일의 체크인 이력 (US-15 통계). 좌석·날짜마다 규칙적으로 만든다.
--   낮 블록: 좌석 s, d일 전 → 9+((3s+d) mod 5)시부터 2+(s mod 3)시간 ((s+d) mod 3 = 0 인 날은 비움)
--   저녁 블록: (s+d) 가 짝수이면 18~21시
--   예약자는 학생 10명(user_id 3~12)에 돌려 배정한다.
-- ---------------------------------------------------------------------
INSERT INTO reservation (user_id, seat_id, start_at, end_at, status, cancel_reason, canceled_by, checked_in_at, penalty_applied, created_at)
WITH RECURSIVE d(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM d WHERE n < 7),
     s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 20)
SELECT 3 + MOD(s.n + d.n, 10), s.n,
       @day - INTERVAL d.n DAY + INTERVAL (9 + MOD(3 * s.n + d.n, 5)) HOUR,
       @day - INTERVAL d.n DAY + INTERVAL (9 + MOD(3 * s.n + d.n, 5) + 2 + MOD(s.n, 3)) HOUR,
       'CHECKED_IN', NULL, NULL,
       @day - INTERVAL d.n DAY + INTERVAL (9 + MOD(3 * s.n + d.n, 5)) HOUR + INTERVAL MOD(s.n, 10) MINUTE,
       0, @day - INTERVAL (d.n + 1) DAY
FROM d CROSS JOIN s
WHERE MOD(s.n + d.n, 3) <> 0
UNION ALL
SELECT 3 + MOD(s.n + d.n + 5, 10), s.n,
       @day - INTERVAL d.n DAY + INTERVAL 18 HOUR,
       @day - INTERVAL d.n DAY + INTERVAL 21 HOUR,
       'CHECKED_IN', NULL, NULL,
       @day - INTERVAL d.n DAY + INTERVAL 18 HOUR + INTERVAL 3 MINUTE,
       0, @day - INTERVAL (d.n + 1) DAY
FROM d CROSS JOIN s
WHERE MOD(s.n + d.n, 2) = 0;

-- 결과 확인
SELECT @now AS demo_now,
       (SELECT COUNT(*) FROM seat) AS seats,
       (SELECT COUNT(*) FROM users) AS users,
       (SELECT COUNT(*) FROM reservation) AS reservations,
       (SELECT COUNT(*) FROM reservation WHERE status = 'RESERVED' AND start_at <= @now) AS waiting_or_noshow;
