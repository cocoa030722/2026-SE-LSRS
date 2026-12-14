import { QRCodeSVG } from 'qrcode.react';

/**
 * US-09 AC1
 * 서버에서 발급한 QR 토큰을 QR 코드로 표시한다.
 *
 * @param {{ qrToken: string | null }} props
 */
export default function ReservationQrCode({ qrToken }) {

  // QR 토큰이 없으면 QR 코드를 표시하지 않는다.
  if (!qrToken) {
    return (
      <section className="panel">
        <h3>예약 QR 코드</h3>
        <p className="hint">
          현재 예약에서는 사용할 수 있는 QR 코드가 없습니다.
        </p>
      </section>
    );
  }

  return (
    <section className="panel">
      <h3>예약 QR 코드</h3>

      <p className="hint">
        예약 시작 시각부터 15분 이내에
        키오스크에서 QR 코드를 스캔해 주세요.
      </p>

      <div
        style={{
          display: 'flex',
          justifyContent: 'center',
          padding: '24px',
          backgroundColor: '#ffffff',
          borderRadius: '8px',
          marginTop: '16px',
        }}
      >
        <QRCodeSVG
          value={qrToken}
          size={240}
          level="H"
          bgColor="#ffffff"
          fgColor="#000000"
          title="좌석 예약 체크인 QR 코드"
        />
      </div>

      <p className="hint" style={{ textAlign: 'center' }}>
        키오스크 카메라에 QR 코드를 보여주세요.
      </p>

      {/* 카메라가 없는 키오스크용: 키오스크의 'QR 토큰 직접 입력'에 붙여 넣는다. 값은 QR 에 담긴 내용과 같다 */}
      <details className="qr-token">
        <summary>카메라가 없을 때: QR 토큰 보기</summary>
        <code className="qr-token-value">{qrToken}</code>
        <button
          type="button"
          onClick={() => navigator.clipboard?.writeText(qrToken).catch(() => {})}
        >
          복사
        </button>
      </details>
    </section>
  );
}
