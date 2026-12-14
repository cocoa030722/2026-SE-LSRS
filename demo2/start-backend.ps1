# 시연용 백엔드 실행. 이 창은 시연 내내 열어 둔다.
#
# 실행: powershell -ExecutionPolicy Bypass -File demo2\start-backend.ps1
#
# 일반 실행(.\gradlew.bat bootRun)과 다른 점은 두 가지다.
#   1. 서버 시각을 오늘 14:05 에 멈춘다 (DEMO_FIXED_TIME). seed-demo2.sql 이 같은 시각을 기준으로 데이터를 만든다.
#      그래서 Seed 를 언제 실행하든, 시연이 몇 시에 시작하든 체크인 대기·노쇼·제한 판정이 같다.
#   2. 노쇼 자동 취소·제한 자동 해제 스케줄러를 10분 대신 10초마다 돌린다 (NOSHOW_SCHEDULER_CRON).
#      Seed 직후 US-10·11 결과가 바로 나오게 하려는 것이다. 명세의 10분 주기는 기본값으로 남아 있다.
# 단말기 키·JWT·QR 서명 키는 application.properties 의 데모용 기본값을 쓴다. 따로 넣을 값은 없다.
# Docker Desktop 이 켜져 있어야 한다. bootRun 이 compose.yaml 의 MySQL·Mailpit 을 함께 띄운다.
# 시연 당일에 켠다. 날짜가 바뀌면 다시 켜고 Seed 를 다시 실행한다.

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$root = Split-Path $PSScriptRoot -Parent

docker info --format '{{.ServerVersion}}' *> $null
if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop 이 꺼져 있습니다. 먼저 실행하세요.' }

$env:DEMO_FIXED_TIME = '14:05'
$env:NOSHOW_SCHEDULER_CRON = '*/10 * * * * *'
Write-Host "서버 시각: $(Get-Date -Format 'yyyy-MM-dd') 14:05 고정 (시연용)"
Write-Host '노쇼 스케줄러 주기: 10초 (시연용)'
Write-Host 'Mailpit(메일 확인): http://127.0.0.1:8025'
Push-Location $root
try { & .\gradlew.bat bootRun } finally { Pop-Location }
