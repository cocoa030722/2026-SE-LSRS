import { useState } from 'react';
import ErrorMessage from '../common/ErrorMessage.jsx';

/** 로컬 시각 → datetime-local 입력 값 "yyyy-MM-ddTHH:mm" */
function toInputValue(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(
    date.getMinutes(),
  )}`;
}

function daysFromNow(days) {
  const date = new Date();
  date.setDate(date.getDate() + days);
  date.setSeconds(0, 0);
  return date;
}

/**
 * 이용 제한 해제일 설정 (FR-A-11·21, US-13 AC2·3).
 *  - 해제 일시까지 학생은 예약할 수 없다 (AC2).
 *  - 과거 일시는 화면에서 먼저 막고, 서버도 거부한다 (AC3). 서버 거부는 error 로 받아 표시한다.
 * 닫았다 열 때 입력이 초기화되도록 open 일 때만 내부 폼을 마운트한다.
 *
 * @param {{
 *   open: boolean,
 *   student: { loginId: string, restrictedUntil: string | null, isRestricted: boolean } | null,
 *   submitting?: boolean,
 *   error?: { message: string } | null,
 *   onClose: () => void,
 *   onConfirm: (until: string) => void,
 * }} props until 은 서버 LocalDateTime 형식 "yyyy-MM-ddTHH:mm:ss"
 */
export default function RestrictionDialog({ open, student, ...props }) {
  if (!open || !student) return null;
  return <RestrictionForm student={student} {...props} />;
}

function RestrictionForm({ student, submitting = false, error = null, onClose, onConfirm }) {
  const [until, setUntil] = useState(() =>
    student.isRestricted && student.restrictedUntil
      ? String(student.restrictedUntil).slice(0, 16)
      : toInputValue(daysFromNow(3)),
  );
  const [inputError, setInputError] = useState(null);

  const handleSubmit = (event) => {
    event.preventDefault();
    if (!until) {
      setInputError({ message: '해제 일시를 입력해 주세요.' });
      return;
    }
    if (new Date(until) <= new Date()) {
      setInputError({ message: '해제 일시는 현재 이후여야 합니다.' });
      return;
    }
    setInputError(null);
    onConfirm(`${until}:00`);
  };

  return (
    <div className="dialog-backdrop">
      <form className="dialog" role="dialog" aria-labelledby="restriction-title" onSubmit={handleSubmit}>
        <h3 id="restriction-title">이용 제한 설정</h3>
        <p className="dialog-summary">학번 {student.loginId}</p>
        <label className="dialog-field">
          해제 일시
          <input
            type="datetime-local"
            value={until}
            min={toInputValue(new Date())}
            onChange={(e) => setUntil(e.target.value)}
            required
          />
        </label>
        <p className="hint">해제 일시까지 이 학생은 좌석을 예약할 수 없습니다.</p>

        <ErrorMessage error={inputError ?? error} />
        <div className="dialog-actions">
          <button type="button" onClick={onClose} disabled={submitting}>
            닫기
          </button>
          <button type="submit" className="primary" disabled={submitting}>
            {submitting ? '저장 중…' : '제한 설정'}
          </button>
        </div>
      </form>
    </div>
  );
}
