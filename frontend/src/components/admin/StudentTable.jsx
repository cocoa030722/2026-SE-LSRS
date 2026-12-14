import EmptyState from '../common/EmptyState.jsx';
import { RESERVATION_STATUS_LABEL } from '../../constants/reservationStatus.js';
import { formatTimeRange } from '../../utils/format.js';

const ACCOUNT_STATUS_LABEL = Object.freeze({ ACTIVE: '활성', PENDING: '인증 대기' });

/** "2026-12-03T10:00:00" → "2026-12-03 10:00" */
function formatDateTime(value) {
  return String(value).replace('T', ' ').slice(0, 16);
}

/**
 * 학생 목록 (US-13 AC1). 학번, 계정 상태, 이용 제한 여부, 노쇼 횟수를 보여 준다.
 * 행마다 이용 제한 설정·해제(AC2), 노쇼 초기화(AC4), 진행 중 예약의 강제 취소(US-14) 진입점을 둔다.
 * 제한 여부는 서버가 계산한 isRestricted 를 그대로 쓴다.
 *
 * @param {{
 *   students: Array<{
 *     studentId: number, loginId: string, status: string, noShowCount: number,
 *     restrictedUntil: string | null, isRestricted: boolean,
 *     reservations: Array<{ reservationId, seatNo, startAt, endAt, status, studentNo }>,
 *   }> | null,
 *   busy?: boolean,
 *   onSetRestriction: (student) => void,
 *   onReleaseRestriction: (student) => void,
 *   onResetNoShow: (student) => void,
 *   onForceCancel: (reservation) => void,
 * }} props students 가 null 이면 아직 검색하지 않은 상태
 */
export default function StudentTable({
  students,
  busy = false,
  onSetRestriction,
  onReleaseRestriction,
  onResetNoShow,
  onForceCancel,
}) {
  if (students === null) return null;
  if (students.length === 0) return <EmptyState message="검색 결과가 없습니다." />;

  return (
    <section className="panel">
      <p className="hint">결과 {students.length}명</p>
      <table className="data-table">
        <thead>
          <tr>
            <th>학번</th>
            <th>계정 상태</th>
            <th>이용 제한</th>
            <th>노쇼</th>
            <th>진행 중 예약</th>
            <th aria-label="동작" />
          </tr>
        </thead>
        <tbody>
          {students.map((student) => (
            <tr key={student.studentId}>
              <td>{student.loginId}</td>
              <td className="nowrap">{ACCOUNT_STATUS_LABEL[student.status] ?? student.status}</td>
              <td>
                {student.isRestricted ? (
                  <span className="status-badge status--auto_cancelled">
                    제한 중 ~ {formatDateTime(student.restrictedUntil)}
                  </span>
                ) : (
                  '없음'
                )}
              </td>
              <td className="nowrap">{student.noShowCount}회</td>
              <td>
                {student.reservations.length === 0 ? (
                  <span className="hint">없음</span>
                ) : (
                  <ul className="reservation-mini-list">
                    {student.reservations.map((reservation) => (
                      <li key={reservation.reservationId}>
                        {reservation.seatNo} · {formatTimeRange(reservation.startAt, reservation.endAt)} ·{' '}
                        {RESERVATION_STATUS_LABEL[reservation.status] ?? reservation.status}
                        {reservation.status === 'RESERVED' && (
                          <button
                            type="button"
                            className="danger"
                            disabled={busy}
                            onClick={() => onForceCancel(reservation)}
                          >
                            강제 취소
                          </button>
                        )}
                      </li>
                    ))}
                  </ul>
                )}
              </td>
              <td className="row-actions">
                {student.isRestricted ? (
                  <button type="button" disabled={busy} onClick={() => onReleaseRestriction(student)}>
                    제한 해제
                  </button>
                ) : null}
                <button type="button" disabled={busy} onClick={() => onSetRestriction(student)}>
                  {student.isRestricted ? '해제일 변경' : '이용 제한'}
                </button>
                <button
                  type="button"
                  disabled={busy || student.noShowCount === 0}
                  onClick={() => onResetNoShow(student)}
                >
                  노쇼 초기화
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
