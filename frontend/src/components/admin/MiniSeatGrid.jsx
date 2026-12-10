import EmptyState from '../common/EmptyState.jsx';
import { DASHBOARD_SEAT_STATUS_LABEL } from '../../constants/seatStatus.js';

/**
 * 전체 좌석 축소 그리드 (FR-A-02, US-12 AC2). 보기 전용이라 좌석을 누를 수 없다.
 * gridRow·gridCol 위치에 빈 좌석·사용 중·체크인 대기를 색으로 구분한다.
 *
 * @param {{ seats: Array<{ seatId: number, seatNo: string, zone: string, gridRow: number, gridCol: number, status: 'AVAILABLE' | 'IN_USE' | 'WAITING' }> }} props
 */
export default function MiniSeatGrid({ seats }) {
  return (
    <section className="panel">
      <h3>좌석 현황</h3>
      <ul className="seat-legend">
        {Object.entries(DASHBOARD_SEAT_STATUS_LABEL).map(([status, label]) => (
          <li key={status}>
            <span className={`seat-swatch seat--${status.toLowerCase()}`} aria-hidden="true" />
            {label}
          </li>
        ))}
      </ul>
      {seats.length === 0 ? (
        <EmptyState message="표시할 좌석이 없습니다." />
      ) : (
        <div className="seat-grid seat-grid--mini" role="img" aria-label="전체 좌석 축소 배치도">
          {seats.map((seat) => {
            const label = DASHBOARD_SEAT_STATUS_LABEL[seat.status] ?? seat.status;
            return (
              <div
                key={seat.seatId}
                className={`seat seat--mini seat--${seat.status.toLowerCase()}`}
                style={{ gridRow: seat.gridRow, gridColumn: seat.gridCol }}
                title={`${seat.seatNo} · ${label}`}
              >
                {seat.seatNo}
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
