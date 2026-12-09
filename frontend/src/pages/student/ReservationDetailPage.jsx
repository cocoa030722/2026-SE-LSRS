import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';

import PageHeader from '../../components/common/PageHeader.jsx';
import ErrorMessage from '../../components/common/ErrorMessage.jsx';
import ReservationQrCode from '../../components/qr/ReservationQrCode.jsx';

import { reservationApi } from '../../api/reservationApi.js';
import { RESERVATION_STATUS_LABEL } from '../../constants/reservationStatus.js';
import { formatTimeRange } from '../../utils/format.js';
import { parseApiError } from '../../utils/apiError.js';
import { paths } from '../../router/paths.js';

/**
 * US-06 AC1, US-09 AC1
 * 본인 예약 상세 정보 및 QR 코드 표시
 */
export default function ReservationDetailPage() {

  // URL에서 예약 ID 가져오기
  const { reservationId } = useParams();

  // 예약 상세 정보
  const [reservation, setReservation] = useState(null);

  // API 요청 상태
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  /**
   * 예약 상세 페이지에 들어왔을 때
   * 서버에서 예약 정보와 QR 토큰을 조회한다.
   */
  useEffect(() => {
    let cancelled = false;

    const loadReservation = async () => {
      setLoading(true);
      setError(null);
      setReservation(null);

      try {
        const response = await reservationApi.getById(
          reservationId
        );

        if (!cancelled) {
          setReservation(response.data);
        }

      } catch (e) {
        if (!cancelled) {
          setError(parseApiError(e));
        }

      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    loadReservation();

    return () => {
      cancelled = true;
    };

  }, [reservationId]);

  return (
    <>
      <PageHeader
        title={`예약 상세 #${reservationId}`}
        stories={['US-06', 'US-09']}
      />

      {loading ? (
        <p className="loading">
          예약 정보를 불러오는 중…
        </p>
      ) : error ? (
        <ErrorMessage error={error} />
      ) : reservation ? (
        <>
          {/* 예약 상세 정보 */}
          <section className="panel">
            <h3>예약 정보</h3>

            <p>
              <strong>예약 번호:</strong>{' '}
              {reservation.reservationId}
            </p>

            <p>
              <strong>좌석 번호:</strong>{' '}
              {reservation.seatNo}
            </p>

            <p>
              <strong>예약 시간:</strong>{' '}
              {formatTimeRange(
                reservation.startAt,
                reservation.endAt
              )}
            </p>

            <p>
              <strong>예약 상태:</strong>{' '}
              {RESERVATION_STATUS_LABEL[
                reservation.status
              ] ?? reservation.status}
            </p>

            <p>
              <strong>QR 체크인:</strong>{' '}
              {reservation.qrToken
                ? 'QR 사용 가능'
                : 'QR 사용 불가'}
            </p>
          </section>

          {/* US-09: QR 코드 표시 */}
          <ReservationQrCode
            qrToken={reservation.qrToken}
          />
        </>
      ) : (
        <p className="hint">
          예약 정보를 찾을 수 없습니다.
        </p>
      )}

      <p>
        <Link to={paths.myReservations}>
          내 예약으로 돌아가기
        </Link>
      </p>
    </>
  );
}
