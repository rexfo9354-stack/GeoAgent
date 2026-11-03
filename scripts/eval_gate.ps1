# 检索评测回归门禁：跑一次真实评测，和基线比，退化就红。
#
# 为什么要有这个：检索质量退化是"安静的"——容器照样 healthy、页面照样能开，
# 只有答非所问变多。单测只能守住指标定义（EvalMetricsTest），守不住数据/分块/重排
# 改动带来的实际召回变化，所以需要一条对真库跑的回归线。
#
# 判定两档（任一不过即失败）：
#   1) 绝对阈值：Recall@5 / MRR 低于下限
#   2) 相对基线：相比上次记录的基线跌幅超过 -MaxDrop（默认 5 个点）
# 用 -UpdateBaseline 把当前结果写成新基线（确认是有意变好/可接受之后再用）。
#
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/eval_gate.ps1
#   powershell ... -UpdateBaseline
#   powershell ... -Soft          # 只报告不拦（观测期 / 本地排查）

[CmdletBinding()]
param(
    [string]$EnvFile = '',
    [long]$TenantId = 1,
    [string]$Mode = 'hybrid',
    [int]$TopK = 5,
    [int[]]$Ks = @(1, 3, 5),
    [double]$MinRecallAt5 = 0.80,
    [double]$MinMrr = 0.75,
    [double]$MaxDrop = 0.05,
    [string]$Baseline = '',
    [switch]$UpdateBaseline,
    [switch]$Soft
)

$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $PSScriptRoot
if (-not $Baseline) { $Baseline = Join-Path $RepoRoot 'config\eval-baseline.json' }

# 响应里有中文（用例/文档标题），按 UTF-8 解码，避免日志里全是乱码
try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false } catch { }
$OutputEncoding = New-Object System.Text.UTF8Encoding $false

function Write-Step($msg) { Write-Host "[eval-gate] $msg" -ForegroundColor Cyan }
function Write-Ok($msg) { Write-Host "[eval-gate] OK   $msg" -ForegroundColor Green }
function Write-Bad($msg) { Write-Host "[eval-gate] FAIL $msg" -ForegroundColor Red }

$knowledgeContainer = 'mag-knowledge-service'
$callerContainer = 'mag-server'

# ---------- 1. 前置：容器在、密钥能取到 ----------
foreach ($c in @($knowledgeContainer, $callerContainer)) {
    $state = (& docker inspect -f '{{.State.Running}}' $c 2>$null)
    if ($LASTEXITCODE -ne 0 -or "$state".Trim() -ne 'true') {
        Write-Bad "容器 $c 未运行，无法评测（先部署再跑门禁）"
        if ($Soft) { exit 0 }
        exit 1
    }
}

$key = (& docker exec $knowledgeContainer printenv MAG_KNOWLEDGE_KEY 2>$null)
if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($key)) {
    Write-Bad "取不到 MAG_KNOWLEDGE_KEY（$knowledgeContainer）"
    if ($Soft) { exit 0 }
    exit 1
}
$key = "$key".Trim()

# ---------- 2. 跑评测 ----------
$payload = @{
    tenantId = $TenantId
    mode     = $Mode
    topK     = $TopK
    ks       = $Ks
} | ConvertTo-Json -Compress

Write-Step "评测: tenant=$TenantId mode=$Mode topK=$TopK ks=$($Ks -join ',')"

# 容器内调（知识服务未映射宿主端口，同 mag-net 用服务名访问）。
# 注意：PowerShell 5.1 把含双引号的字符串传给原生程序时会把引号弄丢（-H "A: B" → -H A:），
# 所以这里脚本体内一律不用双引号，payload 走 stdin（curl -d @-），密钥走环境变量。
$curlScript = 'curl -s -m 300 -X POST http://' + $knowledgeContainer +
              ':8089/knowledge/v1/eval/run -H Content-Type:application/json' +
              ' -H X-Mag-Knowledge-Key:$K -d @-'
$raw = $payload | & docker exec -i -e "K=$key" $callerContainer sh -c $curlScript 2>&1
if ($LASTEXITCODE -ne 0) {
    Write-Bad "调用评测接口失败: $raw"
    if ($Soft) { exit 0 }
    exit 1
}
if ($raw -is [array]) { $raw = $raw -join '' }
try {
    $resp = $raw | ConvertFrom-Json
} catch {
    Write-Bad "评测响应不是 JSON: $("$raw".Substring(0, [Math]::Min(300, "$raw".Length)))"
    if ($Soft) { exit 0 }
    exit 1
}
if ($resp.code -ne 200) {
    Write-Bad "评测接口返回 code=$($resp.code) msg=$($resp.msg)"
    if ($Soft) { exit 0 }
    exit 1
}

$d = $resp.data
$recallCurve = $d.recallCurve
$r1 = if ($recallCurve.PSObject.Properties['1']) { [double]$recallCurve.'1' } else { 0 }
$r5 = if ($recallCurve.PSObject.Properties["$TopK"]) { [double]$recallCurve."$TopK" } else { [double]$d.recallAtK }
$mrr = [double]$d.mrr
$ndcg = [double]$d.ndcg
$hitRate = [double]$d.hitRate

Write-Host ''
Write-Host ("  runId={0}  cases={1}  positive={2}" -f $d.runId, $d.total, $d.positiveTotal)
Write-Host ("  top1 命中率 : {0:P2}" -f $hitRate)
Write-Host ("  Recall@1    : {0:P2}" -f $r1)
Write-Host ("  Recall@$TopK    : {0:P2}" -f $r5)
Write-Host ("  MRR         : {0:F4}" -f $mrr)
Write-Host ("  nDCG@$TopK   : {0:F4}" -f $ndcg)
Write-Host ''

# ---------- 3. 读基线 ----------
$base = $null
if (Test-Path $Baseline) {
    try { $base = Get-Content -Raw -Encoding UTF8 $Baseline | ConvertFrom-Json } catch { $base = $null }
}

$current = [ordered]@{
    updatedAt        = (Get-Date).ToString('s')
    tenantId         = $TenantId
    mode             = $Mode
    topK             = $TopK
    ks               = $Ks
    runId            = $d.runId
    total            = $d.total
    positiveTotal    = $d.positiveTotal
    hitRate          = [Math]::Round($hitRate, 4)
    recallAt1        = [Math]::Round($r1, 4)
    recallAtTopK     = [Math]::Round($r5, 4)
    mrr              = [Math]::Round($mrr, 4)
    ndcg             = [Math]::Round($ndcg, 4)
}

$failures = New-Object System.Collections.Generic.List[string]

# 3.1 绝对阈值
if ($r5 -lt $MinRecallAt5) { $failures.Add(("Recall@{0} {1:F4} < 下限 {2}" -f $TopK, $r5, $MinRecallAt5)) }
if ($mrr -lt $MinMrr) { $failures.Add(("MRR {0:F4} < 下限 {1}" -f $mrr, $MinMrr)) }

# 3.2 相对基线
if ($base) {
    $dR5 = $r5 - [double]$base.recallAtTopK
    $dMrr = $mrr - [double]$base.mrr
    Write-Step ("对比基线（{0}）: Recall@{1} {2}{3:F4}  MRR {4}{5:F4}" -f `
        $base.updatedAt, $TopK, $(if ($dR5 -ge 0) { '+' } else { '' }), $dR5, `
        $(if ($dMrr -ge 0) { '+' } else { '' }), $dMrr)
    if ($dR5 -lt (-1 * $MaxDrop)) { $failures.Add(("Recall@{0} 相对基线跌 {1:F4}（> {2}）" -f $TopK, [Math]::Abs($dR5), $MaxDrop)) }
    if ($dMrr -lt (-1 * $MaxDrop)) { $failures.Add(("MRR 相对基线跌 {0:F4}（> {1}）" -f [Math]::Abs($dMrr), $MaxDrop)) }
} else {
    Write-Step "基线不存在（$Baseline），本次只做绝对阈值判定"
}

# ---------- 4. 落盘 ----------
$logDir = Join-Path $RepoRoot 'logs'
if (-not (Test-Path $logDir)) { New-Item -ItemType Directory -Force -Path $logDir | Out-Null }
$logFile = Join-Path $logDir ("eval_gate_{0}.json" -f (Get-Date -Format 'yyyyMMdd_HHmmss'))
$report = [ordered]@{
    version   = $env:MAG_DEPLOY_VERSION
    generated = (Get-Date).ToString('s')
    current   = $current
    baseline  = $base
    failures  = $failures
    soft      = [bool]$Soft
}
$report | ConvertTo-Json -Depth 6 | Out-File -FilePath $logFile -Encoding utf8
Write-Step "报告: $logFile"

if ($UpdateBaseline) {
    $cfgDir = Split-Path -Parent $Baseline
    if (-not (Test-Path $cfgDir)) { New-Item -ItemType Directory -Force -Path $cfgDir | Out-Null }
    $current | ConvertTo-Json -Depth 4 | Out-File -FilePath $Baseline -Encoding utf8
    Write-Ok "基线已更新: $Baseline"
}

# ---------- 5. 结论 ----------
if ($failures.Count -eq 0) {
    Write-Ok '检索质量回归门禁通过'
    exit 0
}
foreach ($f in $failures) { Write-Bad $f }
if ($Soft) {
    Write-Step 'Soft 模式：只报告不失败'
    exit 0
}
exit 1
