/**
 * 좌석 표시 상태.
 * - 학생 좌석 그리드 4종: FR-R-02 / US-05 AC2
 * - 관리자 축소 그리드 3종: FR-A-02 / US-12 AC2
 *
 * 학생 그리드 4종은 백엔드 SeatStatus 와 같다 (GET /api/seats 의 status).
 * 관리자 축소 그리드 3종은 백엔드 DashboardSeatStatus 와 같다 (GET /api/admin/dashboard 의 seatGrid[].status).
 */
export const SeatStatus = Object.freeze({
  AVAILABLE: 'AVAILABLE',
  IN_USE: 'IN_USE',
  MINE: 'MINE',
  RESERVED: 'RESERVED',
});

export const SEAT_STATUS_LABEL = Object.freeze({
  [SeatStatus.AVAILABLE]: '예약 가능',
  [SeatStatus.IN_USE]: '사용 중',
  [SeatStatus.MINE]: '내 예약',
  [SeatStatus.RESERVED]: '예약됨',
});

export const DashboardSeatStatus = Object.freeze({
  AVAILABLE: 'AVAILABLE',
  IN_USE: 'IN_USE',
  WAITING: 'WAITING',
});

export const DASHBOARD_SEAT_STATUS_LABEL = Object.freeze({
  [DashboardSeatStatus.AVAILABLE]: '빈 좌석',
  [DashboardSeatStatus.IN_USE]: '사용 중',
  [DashboardSeatStatus.WAITING]: '체크인 대기',
});
