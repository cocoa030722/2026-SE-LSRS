import { useState } from 'react';
import ErrorMessage from '../common/ErrorMessage.jsx';
import { ADMIN_CANCEL_REASONS } from '../../constants/cancelReasons.js';
import { formatTimeRange } from '../../utils/format.js';

/**
 * 관리자 강제 취소 (FR-X-20~22, US-14).
 *  - 사유를 고르지 않으면 제출할 수 없다 (AC2). 서버도 사유 없는 요청을 거부한다.
 *  - 노쇼 패널티 부여 여부를 고른다 (AC3). 기본값은 '부여 안 함'이다.
 *  - 서버 거부(없는 예약·이미 종결된 예약, AC4)는 error 로 받아 표시한다.
 *
 * 닫았다 열 때 선택값이 초기화되도록 open 일 때만 내부 폼을 마운트한다.
 *
 * @param {{
 *   open: boolean,
 *   reservation: { reservationId: number, seatNo?: string, startAt?: string, endAt?: string, studentNo?: string } | null,
 *   submitting?: boolean,
 *   error?: { message: string } | null,
 *   onClose: () => void,
 *   onConfirm: (body: { reason: string, applyPenalty: boolean }) => void,
 * }} props
 */
export default function ForceCancelDialog({ open, reservation, ...props }) {
  if (!open || !reservation) return null;
  return <ForceCancelForm reservation={reservation} {...props} />;
}

function ForceCancelForm({ reservation, submitting = false, error = null, onClose, onConfirm }) {
  const [reason, setReason] = useState('');
  const [applyPenalty, setApplyPenalty] = useState(false);

  const handleSubmit = (event) => {
    event.preventDefault();
    if (reason) onConfirm({ reason, applyPenalty });
  };

  return (
    <div className="dialog-backdrop">
      <form className="dialog" role="dialog" aria-labelledby="force-cancel-title" onSubmit={handleSubmit}>
        <h3 id="force-cancel-title">예약 강제 취소</h3>
        <p className="dialog-summary">
          {[
            reservation.studentNo,
            reservation.seatNo,
            reservation.startAt && reservation.endAt && formatTimeRange(reservation.startAt, reservation.endAt),
          ]
            .filter(Boolean)
            .join(' · ') || `예약 #${reservation.reservationId}`}
        </p>

        <fieldset className="reason-options">
          <legend>취소 사유 (필수)</legend>
          {ADMIN_CANCEL_REASONS.map((option) => (
            <label key={option.code}>
              <input
                type="radio"
                name="force-cancel-reason"
                value={option.code}
                checked={reason === option.code}
                onChange={() => setReason(option.code)}
              />
              {option.label}
            </label>
          ))}
        </fieldset>

        <fieldset className="reason-options">
          <legend>노쇼 패널티</legend>
          <label>
            <input
              type="radio"
              name="force-cancel-penalty"
              checked={!applyPenalty}
              onChange={() => setApplyPenalty(false)}
            />
            부여 안 함
          </label>
          <label>
            <input
              type="radio"
              name="force-cancel-penalty"
              checked={applyPenalty}
              onChange={() => setApplyPenalty(true)}
            />
            부여 (노쇼 1회 추가)
          </label>
        </fieldset>
        <p className="hint">취소 즉시 좌석은 다른 학생이 예약할 수 있습니다.</p>

        <ErrorMessage error={error} />
        <div className="dialog-actions">
          <button type="button" onClick={onClose} disabled={submitting}>
            닫기
          </button>
          <button type="submit" className="danger" disabled={!reason || submitting}>
            {submitting ? '취소 중…' : '강제 취소'}
          </button>
        </div>
      </form>
    </div>
  );
}
