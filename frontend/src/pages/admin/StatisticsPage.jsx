import { useCallback, useEffect, useState } from 'react';
import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import StatisticsView from '../../components/admin/StatisticsView.jsx';
import { adminApi } from '../../api/adminApi.js';
import { parseApiError } from '../../utils/apiError.js';

/** 로컬 날짜 → "yyyy-MM-dd" */
function toIsoDate(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function daysAgo(days) {
  const date = new Date();
  date.setDate(date.getDate() - days);
  return toIsoDate(date);
}

/**
 * 좌석 사용 통계 (US-15, Sprint 2)
 *  1. 기간 선택 → adminApi.getStatistics({ from, to }) → 날짜별 가동률 (AC1)
 *  2. 날짜 선택 → adminApi.getStatistics({ from: date, to: date }) → 그날의 시간대별 가동률 (AC2)
 *  3. 기간 안에 체크인 기록이 없으면 안내 (AC4, 응답의 hasData)
 * 가동률 계산은 서버가 한다 (AC3). 화면은 받은 값을 그대로 보여 준다.
 */
export default function StatisticsPage() {
  const [from, setFrom] = useState(() => daysAgo(6));
  const [to, setTo] = useState(() => daysAgo(0));
  const [statistics, setStatistics] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [selectedDate, setSelectedDate] = useState(null);
  const [dayStatistics, setDayStatistics] = useState(null);
  const [dayError, setDayError] = useState(null);

  const load = useCallback(async (range) => {
    setLoading(true);
    setError(null);
    setSelectedDate(null);
    setDayStatistics(null);
    try {
      const response = await adminApi.getStatistics(range);
      setStatistics(response.data);
    } catch (err) {
      setStatistics(null);
      setError(parseApiError(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load({ from: daysAgo(6), to: daysAgo(0) });
  }, [load]);

  const handleSubmit = (event) => {
    event.preventDefault();
    load({ from, to });
  };

  const selectDate = async (date) => {
    setSelectedDate(date);
    setDayStatistics(null);
    setDayError(null);
    try {
      const response = await adminApi.getStatistics({ from: date, to: date });
      setDayStatistics(response.data);
    } catch (err) {
      setDayError(parseApiError(err));
    }
  };

  return (
    <>
      <PageHeader title="사용 통계" stories={['US-15']} />

      <form className="inline-form" onSubmit={handleSubmit}>
        <label>
          시작일
          <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} required />
        </label>
        <label>
          종료일
          <input type="date" value={to} onChange={(e) => setTo(e.target.value)} required />
        </label>
        <button type="submit" className="primary" disabled={loading}>
          조회
        </button>
      </form>
      <ErrorMessage error={error} />

      {loading ? (
        <p className="loading">불러오는 중…</p>
      ) : (
        statistics && (
          <StatisticsView
            statistics={statistics}
            selectedDate={selectedDate}
            dayStatistics={dayStatistics}
            dayError={dayError}
            onSelectDate={selectDate}
          />
        )
      )}
    </>
  );
}
