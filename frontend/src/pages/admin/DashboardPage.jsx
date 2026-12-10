import { useCallback, useEffect, useState } from 'react';
import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import DashboardSummary from '../../components/admin/DashboardSummary.jsx';
import MiniSeatGrid from '../../components/admin/MiniSeatGrid.jsx';
import { adminApi } from '../../api/adminApi.js';
import { useAutoRefresh } from '../../hooks/useAutoRefresh.js';
import { parseApiError } from '../../utils/apiError.js';

/** 대시보드 자동 갱신 주기 (설계서 2장) */
const DASHBOARD_REFRESH_MS = 30_000;

/** Date → "HH:mm:ss" */
function formatClock(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

/**
 * 실시간 이용 현황 대시보드 (US-12, Sprint 2)
 *
 * 데이터 흐름: adminApi.getDashboard() 를 화면 진입 시 한 번, 이후 useAutoRefresh 로 30초마다 호출한다 (AC3).
 * 응답: { summary: { totalSeats, inUseSeats, availableSeats, waitingSeats, utilizationRate }, seatGrid: [...] }
 * 집계는 서버가 한다. 화면은 받은 값을 그대로 보여 준다.
 * 갱신이 실패하면 마지막으로 받은 값을 유지하고 오류만 표시한다.
 */
export default function DashboardPage() {
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [updatedAt, setUpdatedAt] = useState(null);

  const load = useCallback(async () => {
    try {
      const response = await adminApi.getDashboard();
      setDashboard(response.data);
      setUpdatedAt(new Date());
      setError(null);
    } catch (err) {
      setError(parseApiError(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  useAutoRefresh(load, DASHBOARD_REFRESH_MS);

  return (
    <>
      <PageHeader title="대시보드" stories={['US-12']}>
        <div className="dashboard-refresh">
          {updatedAt && <span className="hint">마지막 갱신 {formatClock(updatedAt)} · 30초마다 자동 갱신</span>}
          <button type="button" onClick={load}>
            새로 고침
          </button>
        </div>
      </PageHeader>
      <ErrorMessage error={error} />
      {loading ? (
        <p className="loading">불러오는 중…</p>
      ) : (
        dashboard && (
          <>
            <DashboardSummary summary={dashboard.summary} />
            <MiniSeatGrid seats={dashboard.seatGrid} />
          </>
        )
      )}
    </>
  );
}
