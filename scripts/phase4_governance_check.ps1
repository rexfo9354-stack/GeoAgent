# phase4_governance_check.ps1 — 阶段4 运行治理验收（HTTPS / 追踪 / 密钥占位 / 备份链 / 告警）
# Exit 0 = 全部通过；1 = 有失败项。不修改数据、不执行真实恢复。
# Usage: powershell -File scripts/phase4_governance_check.ps1
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'SilentlyContinue'
$ROOT = $d
$fail = @(); $pass = @()

function Assert($name, [bool]$cond, $detail) {
    if ($cond) { $script:pass += $name } else { $script:fail += ("{0} :: {1}" -f $name, $detail) }
}

Write-Output '=== [1/5] HTTPS 入口（自签 :8443）==='
$portOk = $false
try {
    $t = New-Object Net.Sockets.TcpClient
    $t.Connect('127.0.0.1', 8443); $t.Close(); $portOk = $true
} catch { }
Assert 'https:8443-listen' $portOk 'port not listening'

$certInFront = docker exec mag-front test -f /etc/nginx/certs/mag.crt 2>$null
Assert 'https:cert-in-front' ($LASTEXITCODE -eq 0) 'mag.crt missing in mag-front'

try {
    # curl.exe 跳过自签校验；要求返回 HTML 且带 X-Mag-Trace
    $headers = curl.exe -skI 'https://127.0.0.1:8443/' 2>$null
    $joined = ($headers | Out-String)
    Assert 'https:8443-ok' ($joined -match 'HTTP/\S+\s+200') "headers=$($joined.Substring(0,[Math]::Min(120,$joined.Length)))"
    Assert 'https:trace-header' ($joined -match '(?i)X-Mag-Trace:') 'response missing X-Mag-Trace'
} catch {
    Assert 'https:8443-ok' $false $_.Exception.Message
}

Write-Output '=== [2/5] 追踪贯通（nginx → mag-server）==='
$probeTrace = 'phase4gov' + [guid]::NewGuid().ToString('N').Substring(0, 16)
try {
    $r = curl.exe -sI -H "X-Mag-Trace: $probeTrace" 'http://127.0.0.1:8092/dev-api/actuator/health' 2>$null
    $rh = ($r | Out-String)
    Assert 'trace:echo-front' ($rh -match [regex]::Escape($probeTrace)) "front resp=$($rh.Substring(0,[Math]::Min(160,$rh.Length)))"
} catch {
    Assert 'trace:echo-front' $false $_.Exception.Message
}
try {
    $direct = Invoke-WebRequest "http://127.0.0.1:8083/actuator/health" -Headers @{ 'X-Mag-Trace' = $probeTrace } -UseBasicParsing -TimeoutSec 8
    $echo = $direct.Headers['X-Mag-Trace']
    if (-not $echo) { $echo = $direct.Headers['x-mag-trace'] }
    Assert 'trace:echo-server' ($echo -eq $probeTrace) "server X-Mag-Trace=$echo"
} catch {
    Assert 'trace:echo-server' $false $_.Exception.Message
}

Write-Output '=== [3/5] 密钥离开仓库默认值 ==='
$ex = Join-Path $ROOT 'script\docker\.env.example'
Assert 'secrets:env-example' (Test-Path $ex) '.env.example missing'
if (Test-Path $ex) {
    $txt = Get-Content $ex -Raw -Encoding UTF8
    Assert 'secrets:placeholders' ($txt -match 'CHANGE_ME_') 'expected CHANGE_ME_* placeholders'
    # 拒绝「看起来像真实密钥」的长 hex/base64；允许 CHANGE_ME_* 占位
    $literalGw = ($txt -match 'MAG_GW_INGEST_KEY=(?!CHANGE_ME)[A-Za-z0-9_\-+/=]{24,}')
    Assert 'secrets:no-literal-gw' (-not $literalGw) 'literal gateway key in example'
}

Write-Output '=== [4/5] 备份恢复链（脚本 + 产物存在性）==='
$bak = Join-Path $ROOT 'scripts\backup_data.ps1'
$restoreHint = Join-Path $ROOT 'scripts\export_bundle.ps1'
Assert 'backup:script' (Test-Path $bak) 'backup_data.ps1 missing'
Assert 'backup:export-bundle' (Test-Path $restoreHint) 'export_bundle.ps1 missing'
$bakRoot = Join-Path $ROOT 'sql\backup'
$latest = $null
if (Test-Path $bakRoot) {
    $latest = Get-ChildItem $bakRoot -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
}
if ($latest) {
    $ry = Join-Path $latest.FullName 'ry-vue.sql'
    Assert 'backup:latest-artifact' (Test-Path $ry) "no ry-vue.sql under $($latest.Name)"
} else {
    Write-Output '  (no sql/backup/* yet — run scripts/backup_data.ps1 once for full DR proof)'
    Assert 'backup:latest-artifact' $false 'no sql/backup stamp dir; run backup_data.ps1'
}

Write-Output '=== [5/5] Prometheus 告警规则 ==='
$rules = Join-Path $ROOT 'script\docker\monitoring\prometheus-alerts.yml'
Assert 'alerts:file' (Test-Path $rules) 'prometheus-alerts.yml missing'
$promUp = docker inspect -f '{{.State.Status}}' mag-prometheus 2>$null
if ($promUp -eq 'running') {
    try {
        $rulesApi = Invoke-WebRequest 'http://127.0.0.1:9091/api/v1/rules' -UseBasicParsing -TimeoutSec 5
        $body = [string]$rulesApi.Content
        Assert 'alerts:loaded' ($body -match 'MagOutbox') "rules api missing MagOutbox: $($body.Substring(0,[Math]::Min(100,$body.Length)))"
    } catch {
        Assert 'alerts:loaded' $false $_.Exception.Message
    }
} else {
    Write-Output '  (mag-prometheus not running — start with --profile monitoring)'
    Assert 'alerts:loaded' $false 'prometheus container not running (profile monitoring)'
}

Write-Output ''
Write-Output ("PASS={0}  FAIL={1}" -f $pass.Count, $fail.Count)
if ($fail.Count -gt 0) {
    $fail | ForEach-Object { Write-Output ("  FAIL  {0}" -f $_) }
    Write-Output 'RESULT: FAIL'
    exit 1
}
Write-Output 'RESULT: ALL GREEN'
exit 0
