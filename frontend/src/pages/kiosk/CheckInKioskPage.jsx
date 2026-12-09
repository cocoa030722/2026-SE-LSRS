import { useRef, useState } from 'react';

import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import QrScanner from '../../components/qr/QrScanner.jsx';

import { checkInApi } from '../../api/checkInApi.js';
import { parseApiError } from '../../utils/apiError.js';

/**
 * US-09: 도서관 QR 체크인 키오스크
 */
export default function CheckInKioskPage() {
  const [manualToken, setManualToken] = useState('');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);

  const processingRef = useRef(false);

  /**
   * QR 인식 후 체크인 API 요청
   */
  const handleScan = async (qrToken) => {
    const token = qrToken?.trim();

    // 중복 요청 방지
    if (!token || processingRef.current) {
      return;
    }

    processingRef.current = true;

    setLoading(true);
    setResult(null);
    setError(null);
    setManualToken('');

    try {
      const response = await checkInApi.checkIn({
        qrToken: token,
      });

      // 체크인 성공 결과 저장
      setResult(response.data);

    } catch (e) {
      // 체크인 실패 결과 저장
      setError(parseApiError(e));

    } finally {
      processingRef.current = false;
      setLoading(false);
    }
  };

  /**
   * 카메라가 없는 환경에서 QR 토큰 직접 입력
   */
  const handleManualSubmit = (e) => {
    e.preventDefault();
    void handleScan(manualToken);
  };

  /**
   * 다음 사용자 체크인 준비
   */
  const resetResult = () => {
    setResult(null);
    setError(null);
    setManualToken('');
  };

  return (
    <>
      <PageHeader
        title="QR 체크인"
        stories={['US-09']}
      />

      {/* 1. QR 카메라 스캐너 */}
      <QrScanner
        onScan={handleScan}
        disabled={loading}
      />

      {/* 2. QR 토큰 직접 입력 */}
      <section className="panel">
        <h3>QR 토큰 직접 입력</h3>

        <p className="hint">
          카메라를 사용할 수 없는 경우
          QR 토큰을 직접 입력할 수 있습니다.
        </p>

        <form onSubmit={handleManualSubmit}>
          <input
            type="text"
            value={manualToken}
            onChange={(e) => setManualToken(e.target.value)}
            placeholder="QR 토큰 입력"
            aria-label="QR 토큰"
            autoComplete="off"
            disabled={loading}
            style={{
              width: '100%',
              marginBottom: '12px',
            }}
          />

          <button
            type="submit"
            disabled={loading || !manualToken.trim()}
          >
            체크인 요청
          </button>
        </form>
      </section>

      {/* 3. 처리 중 */}
      {loading && (
        <section className="panel">
          <p className="loading" role="status">
            체크인을 처리하고 있습니다...
          </p>
        </section>
      )}

      {/* 4. 체크인 성공 */}
      {result && (
        <section className="panel">
          <h3>체크인 완료</h3>

          <p>
            좌석 번호: <strong>{result.seatNo}</strong>
          </p>

          <p>
            예약 번호: {result.reservationId}
          </p>

          <p>
            예약 상태: {result.status}
          </p>

          <button
            type="button"
            onClick={resetResult}
          >
            다음 사용자
          </button>
        </section>
      )}

      {/* 5. 체크인 실패 */}
      {error && (
        <section className="panel">
          <h3>체크인 실패</h3>

          <ErrorMessage error={error} />

          <button
            type="button"
            onClick={resetResult}
          >
            다시 시도
          </button>
        </section>
      )}
    </>
  );
}
