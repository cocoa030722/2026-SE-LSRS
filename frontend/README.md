# LSRS Frontend

도서관 좌석 예약 시스템의 React 클라이언트. Sprint 1·2의 US-01~16 화면을 모두 구현했다.
업무 규칙은 서버가 판단하고, 화면은 서버 응답과 `{ code, message }` 오류를 그대로 보여 준다.

## 실행

```bash
cd frontend
npm install
cp .env.example .env.local   # 필요 시 값 수정
npm run dev                  # http://localhost:5173, /api → http://localhost:8080 프록시
```

로그인하면 역할에 따라 첫 화면이 정해진다(학생: 좌석 예약, 관리자: 대시보드). 백엔드 없이 메뉴만 확인하려면 `.env.local`에 `VITE_DEV_MOCK_ROLE=STUDENT` 또는 `ADMIN`을 넣는다(개발 서버에서만 동작).

체크인 단말기(`/kiosk`)는 추가 설정 없이 동작한다. 단말기 키는 데모용 기본값을 쓴다.

- 백엔드: `application.properties`의 `app.device.key` 기본값
- 화면: `.env.development`의 `VITE_DEVICE_KEY` (`npm run dev`가 자동으로 읽는다)

두 값은 같아야 한다. 다르면 체크인은 401이 된다. 키를 바꾸려면 백엔드는 환경 변수 `DEVICE_KEY`, 화면은 `.env.local`의 `VITE_DEVICE_KEY`에 같은 값(32자 이상)을 넣고 개발 서버를 다시 시작한다. Vite는 시작할 때만 이 값을 읽는다.

이 키는 빌드된 JS에 들어가 브라우저에서 누구나 읽을 수 있다. 그래서 데모용으로만 안전하다. 키를 알아도 QR 서명 때문에 남의 예약은 체크인할 수 없지만, 도서관 밖에서 자기 예약을 체크인할 수는 있다. 실제 운영에서는 키오스크 전용 빌드나 기기 인증이 필요하다.

버전은 `docs/기술스택_최신버전.md`를 따른다 (Node 26.13.1, React 19.3.1, Vite 8.3.8, React Router 8.5.1, Axios 1.21.1, qrcode.react 4.2.0, html5-qrcode 2.3.8).

## 구조

```
src/
  api/          Axios 인스턴스(client: JWT, deviceClient: 단말기 키)와 엔드포인트별 모듈 (설계서 4장)
  auth/         AuthProvider·useAuth(인증 상태·Refresh 재발급), RequireAuth(역할별 라우트 가드), tokenStorage
  router/       paths(경로 상수), routes(라우트 트리), router(createBrowserRouter), RootRedirect
  layouts/      AuthLayout(공개), MainLayout(학생·관리자 메뉴), KioskLayout(체크인 단말기)
  pages/        화면 단위. 데이터 조회·상태 보관을 맡는다
  components/   화면 조각. props만 받아 그린다 (common / seat / reservation / qr / admin)
  constants/    역할·예약 상태·좌석 상태·취소 사유
  hooks/        useAutoRefresh (대시보드 30초 갱신 등)
  utils/        apiError ({ code, message } 오류 응답 해석), format (시간대 표시)
```

원칙: 업무 규칙(정책 판정, 중복 검사, 권한 판단)은 서버에 두고 클라이언트는 표시와 입력만 맡는다 (설계서 2장). 화면 단 권한 가드는 편의 기능일 뿐이다.

## 화면 ↔ User Story

| 경로 | 화면 | US |
|---|---|---|
| `/login` | LoginPage | US-02 |
| `/signup`, `/verify-email` | SignupPage, VerifyEmailPage | US-01 |
| `/password-reset`, `/password-reset/confirm` | PasswordReset*Page | US-03 |
| `/seats` | SeatMapPage | US-05, 06, 07 |
| `/reservations` | MyReservationsPage | US-08 |
| `/reservations/:id` | ReservationDetailPage (예약 완료·QR) | US-06, 09 |
| `/account` | AccountPage (비밀번호 변경·탈퇴) | US-03, 04 |
| `/admin` | DashboardPage | US-12 |
| `/admin/students` | StudentManagementPage (제한 관리·강제 취소) | US-13, 14 |
| `/admin/policies` | PolicyManagementPage (시험 기간·정책 파라미터) | US-07 |
| `/admin/statistics` | StatisticsPage | US-15 |
| `/admin/users` | UserRoleManagementPage | US-16 |
| `/kiosk` | CheckInKioskPage | US-09 |

## 백엔드와 맞춘 값

아래 값은 백엔드 enum·설정과 같아야 한다. 백엔드를 바꾸면 함께 바꾼다.

- 좌석 상태 코드 (`constants/seatStatus.js`) — 학생 그리드는 `SeatStatus`, 관리자 대시보드는 `DashboardSeatStatus`
- 취소 사유 코드 (`constants/cancelReasons.js`) — `CancelReason`
- 단말기 키 헤더 이름 `X-Device-Key` (`api/deviceClient.js`) — `DeviceKeyFilter`
