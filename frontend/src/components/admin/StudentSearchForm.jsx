import { useState } from 'react';

/**
 * 학생 검색 (FR-A-10, US-13 AC1). 학번 또는 좌석 번호로 검색한다. 둘 다 비우면 전체 학생을 조회한다.
 * 좌석 번호 검색은 그 좌석을 지금 예약·이용 중인 학생을 찾는다 (서버 판정).
 *
 * @param {{ busy?: boolean, onSearch: (params: { studentNo?: string, seatNo?: string }) => void }} props
 */
export default function StudentSearchForm({ busy = false, onSearch }) {
  const [studentNo, setStudentNo] = useState('');
  const [seatNo, setSeatNo] = useState('');

  const handleSubmit = (event) => {
    event.preventDefault();
    const params = {};
    if (studentNo.trim()) params.studentNo = studentNo.trim();
    if (seatNo.trim()) params.seatNo = seatNo.trim();
    onSearch(params);
  };

  const showAll = () => {
    setStudentNo('');
    setSeatNo('');
    onSearch({});
  };

  return (
    <form className="inline-form" onSubmit={handleSubmit}>
      <label>
        학번
        <input value={studentNo} onChange={(e) => setStudentNo(e.target.value)} placeholder="예: 20260001" />
      </label>
      <label>
        좌석 번호
        <input value={seatNo} onChange={(e) => setSeatNo(e.target.value)} placeholder="예: A-01" />
      </label>
      <button type="submit" className="primary" disabled={busy}>
        검색
      </button>
      <button type="button" onClick={showAll} disabled={busy}>
        전체 보기
      </button>
    </form>
  );
}
