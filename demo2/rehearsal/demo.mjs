// Sprint 2 시연 리허설: 시연 순서(README 3장) 그대로 브라우저로 따라가며 화면에 보여야 할 것을 확인한다.
//
// 전제: 백엔드(demo2\start-backend.ps1)·프론트엔드(npm run dev) 실행 중, seed-demo2.sql 을 막 실행한 상태
// 실행: cd demo2\rehearsal; npm install; node demo.mjs
// 끝나면 데이터가 바뀌어 있다. 실제 시연 전에 seed-demo2.sql 을 다시 실행한다.
import { chromium } from 'playwright-core';

const BASE = 'http://localhost:5173';
const MAILPIT = 'http://127.0.0.1:8025';
const PW = 'Passw0rd!';
const pad = (n) => String(n).padStart(2, '0');
const ymd = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const daysFromToday = (n) => { const d = new Date(); d.setDate(d.getDate() + n); return ymd(d); };

const browser = await chromium.launch({
  executablePath: process.env.EDGE_PATH ?? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: process.env.HEADED ? false : true,
});
let pass = 0, fail = 0;
const check = async (name, fn) => {
  try { await fn(); pass++; console.log('PASS', name); }
  catch (e) {
    fail++; console.log('FAIL', name, '\n     ', String(e.message).split('\n')[0]);
    // 실패한 순간의 화면들을 남긴다 (screenshots/)
    for (const [label, p] of Object.entries(pages)) {
      await p.screenshot({ path: `screenshots/${String(fail).padStart(2, '0')}-${label}.png`, fullPage: true }).catch(() => {});
    }
  }
};
const pages = {};
const newPage = async () => {
  const c = await browser.newContext({ permissions: ['clipboard-read', 'clipboard-write'] });
  const p = await c.newPage(); p.setDefaultTimeout(8000); p.on('dialog', (d) => d.accept()); return p;
};
const has = (p, text, timeout) => p.getByText(text, { exact: false }).first().waitFor({ timeout });
const login = async (p, id, pw = PW) => {
  await p.goto(BASE + '/login');
  await p.getByLabel(/학번/).fill(id); await p.getByLabel('비밀번호').fill(pw);
  await p.getByRole('button', { name: '로그인' }).click();
  await p.waitForURL((url) => !url.pathname.startsWith('/login'));
};
const qrTokenOf = async (p, reservationId) => {
  await p.goto(`${BASE}/reservations/${reservationId}`);
  await p.getByText('카메라가 없을 때: QR 토큰 보기').click();
  return (await p.locator('.qr-token-value').innerText()).trim();
};
const kioskScan = async (k, token) => {
  await k.goto(BASE + '/kiosk');
  await k.getByLabel('QR 토큰').fill(token);
  await k.getByRole('button', { name: '체크인 요청' }).click();
};
const studentRow = (p, loginId) => p.locator('tbody tr', { hasText: loginId }).first();
const searchStudent = async (p, field, value) => {
  await p.getByLabel(field).fill(value);
  await p.getByRole('button', { name: '검색' }).click();
};

const A = await newPage(), K = await newPage(), ADM = await newPage(), C = await newPage(), H = await newPage(), I = await newPage();
Object.assign(pages, { A, K, ADM, C, H, I });
await import('node:fs').then((fs) => fs.mkdirSync('screenshots', { recursive: true }));

console.log('--- (1) US-09 QR 발급·체크인');
let tokenNow;
await check('AC1 내 예약 상세에 QR 표시', async () => {
  await login(A, '20260001');
  tokenNow = await qrTokenOf(A, 1);
  await A.locator('svg[role=img], .panel svg').first().waitFor();
  if (tokenNow.length < 20) throw new Error('토큰이 비었거나 짧음: ' + tokenNow);
});
await check('AC1 다른 학생 예약(3번) 상세는 보이지 않음', async () => {
  await A.goto(BASE + '/reservations/3'); await has(A, '예약을 찾을 수 없습니다');
});
await check('AC2 키오스크에서 체크인 → 완료 메시지·A-01', async () => {
  await kioskScan(K, tokenNow); await has(K, '체크인 완료'); await has(K, 'A-01');
});
await check('AC4 같은 QR 다시 스캔 → 이미 처리됨', async () => {
  await kioskScan(K, tokenNow); await has(K, '이미 처리된 예약입니다');
});
await check('AC3 시작 전(내일) QR → 체크인 가능 시각 안내', async () => {
  const early = await qrTokenOf(A, 9);
  await kioskScan(K, early); await has(K, '체크인 가능 시각');
});
await check('AC2 좌석 조회에서 A-01 사용 중', async () => {
  await A.goto(BASE + '/seats');
  await A.getByRole('button', { name: /^A-01 / }).waitFor();
  const label = await A.getByRole('button', { name: /^A-01 / }).getAttribute('aria-label');
  if (!/사용 중|내 예약/.test(label)) throw new Error(label);
});

console.log('--- (2) US-12 대시보드');
await check('관리자 첫 화면 = 대시보드', async () => {
  await login(ADM, 'admin');
  await ADM.waitForFunction(() => location.pathname === '/admin');
});
await check('AC1 현재 이용 5명 · 체크인 대기 1석 · 가동률 25%', async () => {
  const cards = ADM.getByLabel('이용 현황 요약');
  await cards.getByText('5명').waitFor(); await cards.getByText('1석').first().waitFor(); await cards.getByText('25%').waitFor();
});
await check('AC2 축소 그리드에 사용 중·체크인 대기·빈 좌석 범례', async () => {
  await has(ADM, '사용 중'); await has(ADM, '체크인 대기'); await has(ADM, '빈 좌석');
});

console.log('--- (3) US-10·11 노쇼 자동 취소·이용 제한');
// 노쇼 스케줄러(시연용 10초 주기)가 학생C 를 처리할 때까지 API 로 기다린다 (최대 75초)
const waitForNoShowScheduler = async () => {
  const api = (path, init = {}) => fetch(BASE + '/api' + path, { ...init, headers: { 'Content-Type': 'application/json', ...(init.headers ?? {}) } });
  const { accessToken } = await (await api('/auth/login', { method: 'POST', body: JSON.stringify({ loginId: 'admin', password: PW }) })).json();
  for (let i = 0; i < 15; i++) {
    const [c] = await (await api('/admin/students?studentNo=20260003', { headers: { Authorization: `Bearer ${accessToken}` } })).json();
    if (c?.isRestricted) return;
    if (i === 0) console.log('     (노쇼 스케줄러 실행을 기다리는 중…)');
    await new Promise((r) => setTimeout(r, 5000));
  }
  throw new Error('75초 안에 노쇼 스케줄러가 학생C 를 처리하지 않음');
};
await check('US-10 AC1 학생C 미체크인 예약 → 내 예약에 노쇼(자동 취소) 표시', async () => {
  await waitForNoShowScheduler();
  await login(C, '20260003');
  await C.goto(BASE + '/reservations');
  await C.locator('.status-badge', { hasText: /노쇼|자동 취소/ }).first().waitFor();
});
await check('US-11 AC3 제한된 학생C 예약 시도 → 해제일 안내', async () => {
  await C.goto(BASE + '/seats');
  await C.locator('input[type=date]').fill(daysFromToday(1));
  await C.getByLabel('시작').selectOption('10:00'); await C.getByLabel('종료').selectOption('11:00');
  await C.getByRole('button', { name: /^D-05 / }).click();
  await C.getByRole('button', { name: '예약하기' }).click();
  await has(C, '이후에 예약할 수 있습니다');
});

console.log('--- (4) US-13 학생 관리');
await ADM.getByRole('link', { name: '학생 관리' }).click();
await check('AC1 처음 들어가면 전체 학생 목록', async () => { await has(ADM, '결과 10명'); });
await check('AC1 US-11 결과: 학생C 노쇼 3회·제한 중, 학생D 1회, 학생E 자동 해제 0회', async () => {
  await studentRow(ADM, '20260003').getByText('제한 중').waitFor();
  await studentRow(ADM, '20260003').getByText('3회').waitFor();
  await studentRow(ADM, '20260004').getByText('1회').waitFor();
  await studentRow(ADM, '20260005').getByText('0회').waitFor();
});
await check('AC1 좌석 번호 A-03 검색 → 사용 중인 학생B', async () => {
  await searchStudent(ADM, '좌석 번호', 'A-03'); await has(ADM, '결과 1명'); await studentRow(ADM, '20260002').waitFor();
});
await check('AC1 없는 학번 → 검색 결과 없음 안내', async () => {
  await ADM.getByLabel('좌석 번호').fill('');
  await searchStudent(ADM, '학번', '29999999'); await has(ADM, '검색 결과가 없습니다');
});
await check('AC2 학생F 제한 해제 → 제한 없음·노쇼 0회', async () => {
  await searchStudent(ADM, '학번', '20260006');
  await studentRow(ADM, '20260006').getByRole('button', { name: '제한 해제' }).click();
  await has(ADM, '이용 제한을 해제했습니다');
  await studentRow(ADM, '20260006').getByText('0회').waitFor();
});
await check('AC4 학생G 노쇼 초기화 → 0회', async () => {
  await searchStudent(ADM, '학번', '20260007');
  await studentRow(ADM, '20260007').getByRole('button', { name: '노쇼 초기화' }).click();
  await has(ADM, '노쇼 이력을 초기화했습니다');
  await studentRow(ADM, '20260007').getByText('0회').waitFor();
});
await check('AC2·3 학생D 이용 제한: 과거 일시는 화면이 막고, 미래 일시는 설정됨', async () => {
  await searchStudent(ADM, '학번', '20260004');
  await studentRow(ADM, '20260004').getByRole('button', { name: '이용 제한' }).click();
  const input = ADM.getByLabel('해제 일시');
  await input.evaluate((el) => { el.removeAttribute('min'); });
  await input.fill(`${daysFromToday(-1)}T10:00`);
  await ADM.getByRole('button', { name: '제한 설정' }).click();
  await has(ADM, '해제 일시는 현재 이후여야 합니다');
  await input.fill(`${daysFromToday(2)}T18:00`);
  await ADM.getByRole('button', { name: '제한 설정' }).click();
  await has(ADM, '까지 이용 제한했습니다');
  await studentRow(ADM, '20260004').getByText('제한 중').waitFor();
});

console.log('--- (5) US-14 강제 취소');
await check('AC1·3 학생B 내일 B-01 예약 강제 취소(시설 긴급 점검, 패널티 부여) → 노쇼 1회', async () => {
  await searchStudent(ADM, '학번', '20260002');
  await studentRow(ADM, '20260002').locator('li', { hasText: 'B-01' }).getByRole('button', { name: '강제 취소' }).click();
  const dialog = ADM.getByRole('dialog');
  if (!(await dialog.getByRole('button', { name: '강제 취소' }).isDisabled())) throw new Error('사유 없이 버튼이 켜져 있음 (AC2)');
  await dialog.getByLabel('시설 긴급 점검').check();
  await dialog.getByLabel(/부여 \(노쇼/).check();
  await dialog.getByRole('button', { name: '강제 취소' }).click();
  await has(ADM, '강제 취소했습니다');
  await studentRow(ADM, '20260002').getByText('1회').waitFor();
});

console.log('--- (6) US-15 사용 통계');
await ADM.getByRole('link', { name: '사용 통계' }).click();
await check('AC1 최근 7일 날짜별 가동률', async () => {
  await ADM.getByLabel('시작일').fill(daysFromToday(-7)); await ADM.getByLabel('종료일').fill(daysFromToday(-1));
  await ADM.getByRole('button', { name: '조회' }).click();
  await has(ADM, '날짜별 가동률');
});
await check('AC2 날짜를 누르면 시간대별 가동률', async () => {
  await ADM.getByRole('button', { name: daysFromToday(-1) }).click();
  await has(ADM, '시간대별');
});
await check('AC4 데이터 없는 기간 → 안내', async () => {
  await ADM.getByLabel('시작일').fill(daysFromToday(-60)); await ADM.getByLabel('종료일').fill(daysFromToday(-50));
  await ADM.getByRole('button', { name: '조회' }).click();
  await has(ADM, '통계를 표시할 수 없습니다');
});

console.log('--- (7) US-16 권한 부여·회수');
await ADM.getByRole('link', { name: '권한 관리' }).click();
await check('AC1 학생I 에게 권한 부여 → 다음 로그인부터 관리자 메뉴', async () => {
  await ADM.getByPlaceholder('예: 20260001').fill('20260009');
  await ADM.getByRole('button', { name: '검색', exact: true }).click();
  await ADM.getByRole('button', { name: '관리자 권한 부여' }).click();
  await has(ADM, '관리자 권한을 부여했습니다');
  await login(I, '20260009'); await I.waitForFunction(() => location.pathname === '/admin');
});
await check('AC2 권한 회수 → 학생I 는 관리자 화면에서 밀려남', async () => {
  await ADM.locator('tr', { hasText: '20260009' }).first().getByRole('button', { name: '권한 회수' }).click();
  await has(ADM, '관리자 권한을 회수했습니다');
  await I.goto(BASE + '/admin/students');
  await I.waitForURL((url) => /\/login|\/seats|\/forbidden/.test(url.pathname));
});
await check('AC3 admin2 회수 후 마지막 관리자(나) 회수 → 거부 안내', async () => {
  await ADM.locator('tr', { hasText: 'admin2' }).first().getByRole('button', { name: '권한 회수' }).click();
  await has(ADM, 'admin2: 관리자 권한을 회수했습니다');
  await ADM.locator('tr', { hasText: '(나)' }).first().getByRole('button', { name: '권한 회수' }).click();
  await has(ADM, '마지막 남은 관리자의 권한은 회수할 수 없습니다');
  // 정리: admin2 권한 복구
  await ADM.getByPlaceholder('예: 20260001').fill('admin2');
  await ADM.getByRole('button', { name: '검색', exact: true }).click();
  await ADM.getByRole('button', { name: '관리자 권한 부여' }).click();
  await has(ADM, 'admin2: 관리자 권한을 부여했습니다');
});

console.log('--- (8) US-03 비밀번호 변경·재설정');
await check('AC2 기존 비밀번호 틀림 → 안내', async () => {
  await login(H, '20260008'); await H.goto(BASE + '/account');
  await H.getByLabel('현재 비밀번호').fill('Wrong000!'); await H.getByLabel('새 비밀번호', { exact: true }).fill('NewPassw0rd!');
  await H.getByLabel('새 비밀번호 확인').fill('NewPassw0rd!');
  await H.getByRole('button', { name: /비밀번호 변경/ }).click();
  await has(H, '현재 비밀번호가 올바르지 않습니다');
});
await check('AC1 변경 → 즉시 로그아웃 → 새 비밀번호로 로그인', async () => {
  await H.getByLabel('현재 비밀번호').fill(PW);
  await H.getByRole('button', { name: /비밀번호 변경/ }).click();
  await H.waitForURL('**/login');
  await login(H, '20260008', 'NewPassw0rd!');
});
await check('AC3·4 재설정 메일(Mailpit) 링크로 새 비밀번호 설정', async () => {
  const P = await newPage();
  await P.goto(BASE + '/password-reset');
  await P.getByLabel('이메일').fill('student8@univ.ac.kr');
  await P.getByRole('button', { name: '재설정 이메일 보내기' }).click();
  await has(P, '등록된 계정이 있다면');
  await P.waitForTimeout(1000);
  const list = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent('to:student8@univ.ac.kr')}`)).json();
  const msg = await (await fetch(`${MAILPIT}/api/v1/message/${list.messages[0].ID}`)).json();
  const link = msg.Text.match(/http\S+/)[0];
  await P.goto(link.replace('http://127.0.0.1:5173', BASE));
  await P.getByLabel('새 비밀번호', { exact: true }).fill('Reset0000!');
  await P.getByLabel('새 비밀번호 확인').fill('Reset0000!');
  await P.getByRole('button', { name: '새 비밀번호 설정' }).click();
  await P.waitForTimeout(800);
  await login(P, '20260008', 'Reset0000!');
});

console.log(`\nRESULT pass=${pass} fail=${fail}`);
await browser.close();
process.exit(fail ? 1 : 0);
