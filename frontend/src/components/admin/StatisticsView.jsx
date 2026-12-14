import EmptyState from '../common/EmptyState.jsx';
import ErrorMessage from '../common/ErrorMessage.jsx';

/** 분 → 시간 수 "12.5" (정수면 소수점 없이, 단위 글자 없음) */
function formatHours(minutes) {
  const hours = minutes / 60;
  return `${Number.isInteger(hours) ? hours : hours.toFixed(1)}`;
}

function RateBar({ rate }) {
  return (
    <span className="rate-bar" aria-hidden="true">
      <span className="rate-bar-fill" style={{ width: `${Math.min(rate, 100)}%` }} />
    </span>
  );
}

/**
 * 날짜별·시간대별 가동률 (FR-A-03, US-15).
 * 가동률 = 체크인된 예약의 점유 시간 ÷ (활성 좌석 수 × 운영 시간) (설계서 3장). 값은 서버가 계산한다.
 *
 * @param {{
 *   statistics: { from, to, activeSeatCount, operatingHours, hasData, daily: Array, hourly: Array },
 *   selectedDate: string | null,
 *   dayStatistics: object | null,
 *   dayError: { message: string } | null,
 *   onSelectDate: (date: string) => void,
 * }} props statistics·dayStatistics 는 GET /admin/statistics 응답
 */
export default function StatisticsView({ statistics, selectedDate, dayStatistics, dayError, onSelectDate }) {
  if (!statistics.hasData) {
    return <EmptyState message="선택한 기간에 체크인된 예약이 없어 통계를 표시할 수 없습니다." />;
  }

  return (
    <>
      <p className="hint">
        활성 좌석 {statistics.activeSeatCount}석 · 운영 시간 {statistics.operatingHours} 기준. 체크인된 예약만
        계산합니다. 날짜를 누르면 시간대별 가동률을 봅니다.
      </p>

      <section className="panel">
        <h3>날짜별 가동률</h3>
        <table className="data-table">
          <thead>
            <tr>
              <th>날짜</th>
              <th>가동률</th>
              <th>사용 / 수용</th>
            </tr>
          </thead>
          <tbody>
            {statistics.daily.map((day) => (
              <tr key={day.date} className={day.date === selectedDate ? 'row--selected' : undefined}>
                <td>
                  <button type="button" className="link-button" onClick={() => onSelectDate(day.date)}>
                    {day.date}
                  </button>
                </td>
                <td>
                  <RateBar rate={day.utilizationRate} /> {day.utilizationRate}%
                </td>
                <td>
                  {formatHours(day.usedMinutes)} / {formatHours(day.capacityMinutes)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      {selectedDate && (
        <section className="panel">
          <h3>{selectedDate} 시간대별 가동률</h3>
          <ErrorMessage error={dayError} />
          {!dayStatistics && !dayError && <p className="loading">불러오는 중…</p>}
          {dayStatistics &&
            (dayStatistics.hasData ? (
              <table className="data-table">
                <thead>
                  <tr>
                    <th>시간대</th>
                    <th>가동률</th>
                    <th>사용 / 수용</th>
                  </tr>
                </thead>
                <tbody>
                  {dayStatistics.hourly.map((slot) => (
                    <tr key={slot.hour}>
                      <td>
                        {String(slot.hour).padStart(2, '0')}:00~{String(slot.hour + 1).padStart(2, '0')}:00
                      </td>
                      <td>
                        <RateBar rate={slot.utilizationRate} /> {slot.utilizationRate}%
                      </td>
                      <td>
                        {formatHours(slot.usedMinutes)} / {formatHours(slot.capacityMinutes)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            ) : (
              <EmptyState message="이 날짜에는 체크인된 예약이 없습니다." />
            ))}
        </section>
      )}
    </>
  );
}
