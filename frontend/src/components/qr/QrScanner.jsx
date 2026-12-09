import { useCallback, useEffect, useRef, useState } from 'react';
import { Html5Qrcode } from 'html5-qrcode';

const READER_ID = 'lsrs-qr-reader';

/**
 * US-09: 키오스크 카메라 QR 스캐너
 *
 * QR을 인식하면 onScan(qrToken)을 호출한다.
 * 실제 체크인 처리는 상위 컴포넌트가 담당한다.
 */
export default function QrScanner({ onScan, disabled = false }) {
  const scannerRef = useRef(null);
  const startingRef = useRef(false);
  const handledRef = useRef(false);
  const onScanRef = useRef(onScan);
  const disabledRef = useRef(disabled);

  const [scanning, setScanning] = useState(false);
  const [error, setError] = useState('');

  onScanRef.current = onScan;
  disabledRef.current = disabled;

  // 카메라 정지 및 자원 정리
  const stopScanner = useCallback(async () => {
    const scanner = scannerRef.current;

    if (!scanner) return;

    scannerRef.current = null;

    try {
      if (scanner.isScanning) {
        await scanner.stop();
      }
    } catch {
      // 카메라가 이미 종료된 경우
    }

    try {
      scanner.clear();
    } catch {
      // 초기화 도중 종료된 경우
    }

    setScanning(false);
  }, []);

  // 페이지를 벗어나면 카메라 종료
  useEffect(() => {
    return () => {
      void stopScanner();
    };
  }, [stopScanner]);

  // 체크인 처리 중에는 스캐너 중지
  useEffect(() => {
    if (disabled) {
      void stopScanner();
    }
  }, [disabled, stopScanner]);

  // 카메라 QR 스캔 시작
  const startScanner = async () => {
    if (startingRef.current || scannerRef.current || disabled) {
      return;
    }

    startingRef.current = true;
    handledRef.current = false;
    setError('');

    const scanner = new Html5Qrcode(READER_ID, {
      verbose: false,
    });

    scannerRef.current = scanner;

    try {
      await scanner.start(
        { facingMode: 'environment' },
        {
          fps: 10,
          qrbox: { width: 220, height: 220 },
        },
        (decodedText) => {
          // 하나의 QR을 여러 번 처리하지 않도록 방지
          if (handledRef.current || disabledRef.current) {
            return;
          }

          handledRef.current = true;

          // QR 인식 시 카메라 중지
          void stopScanner();

          // 인식한 토큰을 상위 컴포넌트로 전달
          onScanRef.current(decodedText);
        },
        () => {
          // QR을 인식하지 못한 프레임은 무시
        }
      );

      if (scannerRef.current === scanner) {
        setScanning(true);
      } else {
        // 시작 중 컴포넌트가 종료된 경우
        if (scanner.isScanning) {
          await scanner.stop();
        }
        try {
          scanner.clear();
        } catch {
          // 이미 정리된 경우
        }
      }
    } catch {
      setError(
        '카메라를 사용할 수 없습니다. 카메라 권한을 확인하거나 QR 토큰을 직접 입력해 주세요.'
      );

      if (scannerRef.current === scanner) {
        scannerRef.current = null;
      }

      try {
        if (!scanner.isScanning) {
          scanner.clear();
        }
      } catch {
        // 초기화 실패
      }

      setScanning(false);
    } finally {
      startingRef.current = false;
    }
  };

  return (
    <section className="panel">
      <h3>QR 코드 스캔</h3>

      <p className="hint">
        학생의 예약 QR 코드를 카메라에 보여주세요.
      </p>

      <div
        id={READER_ID}
        style={{
          width: '100%',
          maxWidth: '400px',
          margin: '20px auto',
        }}
      />

      {error && (
        <p className="error-message" role="alert">
          {error}
        </p>
      )}

      <div style={{ textAlign: 'center' }}>
        {!scanning ? (
          <button
            type="button"
            onClick={startScanner}
            disabled={disabled || startingRef.current}
          >
            카메라 스캔 시작
          </button>
        ) : (
          <button
            type="button"
            onClick={() => void stopScanner()}
          >
            카메라 스캔 중지
          </button>
        )}
      </div>
    </section>
  );
}
