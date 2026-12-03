/** 정책 파라미터 키의 화면 표시 이름 (백엔드 PolicyKey). 목록에 없는 키는 키 이름을 그대로 보여 준다. */
export const POLICY_KEY_LABEL = Object.freeze({
  NORMAL_DAYS: '평상시 예약 가능 기간 (오늘 ~ +N일)',
  NORMAL_MAX_HOURS: '평상시 최대 이용 시간 (시간)',
  EXAM_DAYS: '시험 기간 예약 가능 기간 (오늘 ~ +N일)',
  EXAM_MAX_HOURS: '시험 기간 최대 이용 시간 (시간)',
  CHECKIN_WINDOW_MIN: '체크인 가능 시간 (분)',
  NOSHOW_THRESHOLD: '노쇼 기준 횟수 (이 횟수 이상이면 이용 제한)',
  RESTRICTION_DAYS: '이용 제한 기간 (일)',
  OPEN_HOUR: '운영 시작 시각 (시, 0~23)',
  CLOSE_HOUR: '운영 종료 시각 (시, 1~24)',
});
