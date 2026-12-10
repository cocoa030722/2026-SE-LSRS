/**
 * 현재 이용 인원·잔여 좌석·가동률 (FR-A-01, US-12 AC1).
 * 값은 서버가 계산한다. 가동률 = 이용 인원 ÷ 활성 좌석 × 100 (설계서 3장).
 *
 * @param {{ summary: { totalSeats: number, inUseSeats: number, availableSeats: number, waitingSeats: number, utilizationRate: number } | null }} props
 */
export default function DashboardSummary({ summary }) {
  if (!summary) return null;

  const cards = [
    { label: '현재 이용 인원', value: `${summary.inUseSeats}명` },
    { label: '잔여 좌석', value: `${summary.availableSeats}석` },
    { label: '체크인 대기', value: `${summary.waitingSeats}석` },
    { label: '가동률', value: `${summary.utilizationRate}%` },
  ];

  return (
    <section className="summary-cards" aria-label="이용 현황 요약">
      {cards.map((card) => (
        <div key={card.label} className="summary-card">
          <span className="summary-card-label">{card.label}</span>
          <strong className="summary-card-value">{card.value}</strong>
        </div>
      ))}
      <p className="hint summary-total">활성 좌석 {summary.totalSeats}석 기준</p>
    </section>
  );
}
