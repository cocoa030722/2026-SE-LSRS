# compose MySQL 컨테이너에 SQL 파일을 실행한다 (Seed·정리용).
#
# 실행: powershell -ExecutionPolicy Bypass -File demo2\run-sql.ps1                 # seed-demo2.sql
#       powershell -ExecutionPolicy Bypass -File demo2\run-sql.ps1 cleanup-demo2.sql
#
# 백엔드(bootRun)가 compose.yaml 의 MySQL 을 띄운 뒤에 실행한다. 컨테이너 이름은 자동으로 찾는다.
# PowerShell 파이프(Get-Content | docker exec)는 쓰지 않는다: BOM 이 붙어 ERROR 1064 가 난다.
# 대신 cmd 의 '<' 로 파일 바이트를 그대로 넘긴다.

param([string]$File = 'seed-demo2.sql')

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$ErrorActionPreference = 'Stop'

$path = if ([System.IO.Path]::IsPathRooted($File)) { $File } else { Join-Path $PSScriptRoot $File }
if (-not (Test-Path $path)) { throw "SQL 파일이 없습니다: $path" }

$container = docker ps --format '{{.Names}}' | Where-Object { $_ -match 'lsrs.*mysql' } | Select-Object -First 1
if (-not $container) {
    throw 'MySQL 컨테이너가 없습니다. 먼저 demo2\start-backend.ps1 로 백엔드를 실행하세요.'
}

Write-Host "[$container] $([System.IO.Path]::GetFileName($path)) 실행"
cmd /c "docker exec -i $container mysql --default-character-set=utf8mb4 -ulsrs -plsrs lsrs < `"$path`" 2>&1"
if ($LASTEXITCODE -ne 0) { throw "SQL 실행 실패 (exit $LASTEXITCODE)" }
Write-Host '완료'
