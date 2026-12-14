# Sprint 2 예외·경계 케이스를 API 로 직접 확인하는 스크립트 (루브릭 2번 "예외·경계 처리")
# 화면이 버튼을 숨기거나 입력을 막아 화면으로는 보낼 수 없는 요청을 서버가 거부하는지 보여 준다.
#
# 전제: demo2\start-backend.ps1 로 백엔드 실행 중(기본 http://localhost:8080), seed-demo2.sql 실행 뒤
#   Seed 예약 ID: 1=학생A 체크인 대기 A-01, 3=학생B 사용 중 A-03, 9=학생A 내일 A-02, 11=학생A 취소됨
# 실행: powershell -ExecutionPolicy Bypass -File demo2\api-checks.ps1
#
# 바꾸는 데이터: US-16 확인에서 admin2 권한을 회수했다가 다시 부여한다. 비밀번호 재설정 메일 1통이 Mailpit 에 쌓인다.
# 나머지는 모두 거부되는 요청이라 데이터가 바뀌지 않는다. 그래도 시연 직전에는 Seed 를 다시 실행한다.

param(
    [string]$Base = 'http://localhost:8080',
    [string]$Password = 'Passw0rd!',
    [string]$DeviceKey = 'demo-only-kiosk-device-key-change-before-production'
)

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# 응답 상태 코드와 본문을 돌려준다. 4xx/5xx 도 예외 없이 처리한다.
function Invoke-Api {
    param([string]$Method, [string]$Path, [string]$Token, $Body, [hashtable]$Headers = @{})
    $h = @{} + $Headers
    if ($Token) { $h['Authorization'] = "Bearer $Token" }
    $req = @{ Uri = "$Base$Path"; Method = $Method; Headers = $h; UseBasicParsing = $true }
    if ($null -ne $Body) {
        $req['ContentType'] = 'application/json; charset=utf-8'
        $req['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress))
    }
    try {
        $r = Invoke-WebRequest @req
        $content = if ($r.Content -is [byte[]]) { [System.Text.Encoding]::UTF8.GetString($r.Content) } else { $r.Content }
        return [pscustomobject]@{ Status = [int]$r.StatusCode; Body = $content }
    } catch {
        $resp = $_.Exception.Response
        if ($null -eq $resp) { throw }
        # PowerShell 5.1 은 오류 본문을 ErrorDetails 에 먼저 읽어 둔다. 응답 스트림은 비어 있을 수 있다.
        if ($_.ErrorDetails -and $_.ErrorDetails.Message) {
            return [pscustomobject]@{ Status = [int]$resp.StatusCode; Body = $_.ErrorDetails.Message }
        }
        $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        return [pscustomobject]@{ Status = [int]$resp.StatusCode; Body = $reader.ReadToEnd() }
    }
}

function Get-Login([string]$LoginId) {
    $r = Invoke-Api POST '/api/auth/login' $null @{ loginId = $LoginId; password = $Password }
    if ($r.Status -ne 200) { throw "로그인 실패($LoginId): $($r.Status) $($r.Body)" }
    return ($r.Body | ConvertFrom-Json)
}

$script:pass = 0
$script:fail = 0

# 기대한 상태 코드인지 확인하고, 서버가 준 응답 본문을 그대로 보여 준다 (화면에 나올 안내 문구)
function Assert-Api {
    param([string]$Name, [int]$Expect, $Response)
    $ok = ($Response.Status -eq $Expect)
    if ($ok) { $script:pass++ } else { $script:fail++ }
    $mark = if ($ok) { 'PASS' } else { 'FAIL' }
    Write-Host ("{0} {1}  (기대 {2} / 실제 {3})" -f $mark, $Name, $Expect, $Response.Status)
    Write-Host ("     응답: {0}" -f $Response.Body)
}

function Assert-True([string]$Name, [bool]$Ok, [string]$Detail) {
    if ($Ok) { $script:pass++ } else { $script:fail++ }
    Write-Host ("{0} {1}" -f $(if ($Ok) { 'PASS' } else { 'FAIL' }), $Name)
    if ($Detail) { Write-Host "     $Detail" }
}

$admin = (Get-Login 'admin').accessToken
$studentA = (Get-Login '20260001').accessToken
$device = @{ 'X-Device-Key' = $DeviceKey }

Write-Host "`n=== US-09 QR 체크인 ==="
$r = Invoke-Api GET '/api/reservations/3' $studentA
Assert-Api 'AC1 다른 학생(학생B) 예약의 QR 조회 → 존재 여부 비노출' 404 $r

$r = Invoke-Api POST '/api/check-ins' $null @{ qrToken = 'v1:1:1.forged-signature' } $device
Assert-Api 'AC4 위·변조된 QR' 400 $r

$early = Invoke-Api GET '/api/reservations/9' $studentA
$earlyQr = ($early.Body | ConvertFrom-Json).qrToken
$r = Invoke-Api POST '/api/check-ins' $null @{ qrToken = $earlyQr } $device
Assert-Api 'AC3 시작 전(내일 예약) QR → 체크인 가능 시각 안내' 409 $r

$r = Invoke-Api POST '/api/check-ins' $null @{ qrToken = $earlyQr }
Assert-Api '단말기 키 없이 체크인 요청' 401 $r

Write-Host "`n=== US-11 이용 제한 ==="
# Seed 직후면 노쇼 스케줄러(시연용 10초 주기)가 아직 학생C 를 제한하지 않았을 수 있다. 최대 75초 기다린다.
for ($i = 0; $i -lt 15; $i++) {
    $c = Invoke-Api GET '/api/admin/students?studentNo=20260003' $admin
    if ((($c.Body | ConvertFrom-Json) | Select-Object -First 1).isRestricted) { break }
    if ($i -eq 0) { Write-Host '     (노쇼 스케줄러 실행을 기다리는 중…)' }
    Start-Sleep -Seconds 5
}
$studentC = (Get-Login '20260003').accessToken
$tomorrow = (Get-Date).AddDays(1).ToString('yyyy-MM-dd')
$r = Invoke-Api POST '/api/reservations' $studentC @{ seatId = 20; startAt = "${tomorrow}T10:00:00"; endAt = "${tomorrow}T11:00:00" }
Assert-Api 'AC3 노쇼 3회로 제한된 학생C 예약 → 해제일 안내' 403 $r

Write-Host "`n=== US-12·FR-U-12 권한 분리 ==="
$r = Invoke-Api GET '/api/admin/dashboard' $studentA
Assert-Api 'US-12 AC4 학생이 대시보드 호출' 403 $r
$r = Invoke-Api GET '/api/reservations/me' $admin
Assert-Api '관리자가 학생 전용 예약 API 호출' 403 $r

Write-Host "`n=== US-13 이용 제한 관리 ==="
$past = (Get-Date).AddDays(-1).ToString('yyyy-MM-ddTHH:mm:ss')
$r = Invoke-Api PUT '/api/admin/students/6/restriction' $admin @{ until = $past }
Assert-Api 'AC3 과거 해제일로 제한 설정 (화면은 날짜 선택에서 막음)' 400 $r
$r = Invoke-Api PUT '/api/admin/students/999/restriction' $admin @{ until = (Get-Date).AddDays(3).ToString('yyyy-MM-ddTHH:mm:ss') }
Assert-Api 'AC3 없는 학생' 404 $r
$r = Invoke-Api DELETE '/api/admin/students/6/restriction' $admin
Assert-Api 'AC3 제한 상태가 아닌 학생D 의 제한 해제 (화면은 버튼이 없음)' 400 $r
$r = Invoke-Api GET '/api/admin/students?studentNo=29999999' $admin
Assert-True 'AC1 검색 결과 없음 → 빈 목록 (화면은 "검색 결과가 없습니다.")' ($r.Status -eq 200 -and $r.Body -eq '[]') "응답: $($r.Body)"

Write-Host "`n=== US-14 강제 취소 ==="
$r = Invoke-Api PUT '/api/admin/reservations/9/cancel' $admin @{ applyPenalty = $false }
Assert-Api 'AC2 사유 없이 강제 취소 (화면은 사유를 골라야 버튼이 켜짐)' 400 $r
$r = Invoke-Api PUT '/api/admin/reservations/11/cancel' $admin @{ reason = 'OTHER'; applyPenalty = $false }
Assert-Api 'AC4 이미 취소된 예약' 409 $r
$r = Invoke-Api PUT '/api/admin/reservations/99999/cancel' $admin @{ reason = 'OTHER'; applyPenalty = $false }
Assert-Api 'AC4 없는 예약' 404 $r

Write-Host "`n=== US-15 사용 통계 ==="
$from = (Get-Date).AddDays(-60).ToString('yyyy-MM-dd'); $to = (Get-Date).AddDays(-50).ToString('yyyy-MM-dd')
$r = Invoke-Api GET "/api/admin/statistics?from=$from&to=$to" $admin
Assert-True 'AC4 데이터 없는 기간 → hasData=false (화면은 안내 문구)' ($r.Status -eq 200 -and ($r.Body | ConvertFrom-Json).hasData -eq $false) "기간 $from ~ $to"
$r = Invoke-Api GET "/api/admin/statistics?from=$to&to=$from" $admin
Assert-Api '시작일이 종료일보다 늦은 기간' 400 $r

Write-Host "`n=== US-16 권한 부여·회수 ==="
$r = Invoke-Api PUT '/api/admin/users/2/role' $admin @{ role = 'STUDENT' }
Assert-Api '준비: admin2 권한 회수 → admin 이 유일한 관리자' 200 $r
try {
    $r = Invoke-Api PUT '/api/admin/users/1/role' $admin @{ role = 'STUDENT' }
    Assert-Api 'AC3 마지막 관리자(admin 자신) 권한 회수' 409 $r
} finally {
    $r = Invoke-Api PUT '/api/admin/users/2/role' $admin @{ role = 'ADMIN' }
    Write-Host ("[정리] admin2 권한 다시 부여 → {0}" -f $r.Status)
}

Write-Host "`n=== US-03 비밀번호 ==="
$h = (Get-Login '20260008').accessToken
$r = Invoke-Api PUT '/api/users/me/password' $h @{ currentPassword = 'Wrong0000!'; newPassword = 'NewPassw0rd!' }
Assert-Api 'AC2 기존 비밀번호 틀림' 400 $r
$r = Invoke-Api PUT '/api/users/me/password' $h @{ currentPassword = $Password; newPassword = 'abcdefgh' }
Assert-Api 'AC2 새 비밀번호 규칙 위반 (숫자·특수문자 없음)' 400 $r
$known = Invoke-Api POST '/api/auth/password-reset' $null @{ email = 'student8@univ.ac.kr' }
$unknown = Invoke-Api POST '/api/auth/password-reset' $null @{ email = 'nobody@univ.ac.kr' }
Assert-True 'AC4 가입/미가입 이메일 재설정 요청 → 같은 응답' ($known.Status -eq $unknown.Status -and $known.Body -eq $unknown.Body) "응답: $($known.Status) $($known.Body)"

Write-Host "`n=== US-02 Refresh 토큰 (Sprint 1 이월) ==="
$s = Get-Login '20260010'
$r1 = Invoke-Api POST '/api/auth/token/refresh' $null @{ refreshToken = $s.refreshToken }
Assert-Api 'Refresh 로 새 토큰 발급' 200 $r1
$r = Invoke-Api POST '/api/auth/token/refresh' $null @{ refreshToken = $s.refreshToken }
Assert-Api '한 번 쓴 Refresh 재사용 (rotation)' 401 $r
$new = $r1.Body | ConvertFrom-Json
$null = Invoke-Api POST '/api/auth/logout' $null @{ refreshToken = $new.refreshToken }
$r = Invoke-Api POST '/api/auth/token/refresh' $null @{ refreshToken = $new.refreshToken }
Assert-Api '로그아웃한 Refresh 재사용 (서버 로그아웃)' 401 $r

Write-Host ("`nRESULT pass={0} fail={1}" -f $script:pass, $script:fail)
if ($script:fail -gt 0) { exit 1 }
