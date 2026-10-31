# smoke_test.ps1 - mag-stack 部署后冒烟（E3.3）
#
# 8 条阻塞检查 + 3 条观察项。任一阻塞失败 exit=1，部署流水线据此自动回滚。
# 观察项（面板/registry/gitea）不在应用发布名单里，坏了不该回滚应用，只 WARN。
#
# 用法：
#   powershell -File scripts/smoke_test.ps1              # 全量
#   powershell -File scripts/smoke_test.ps1 -Timeout 10  # 单条 HTTP 超时(秒)
#   powershell -File scripts/smoke_test.ps1 -Json        # 供程序消费
param(
    [int]$Timeout = 10,
    [switch]$Json
)
$ErrorActionPreference = 'Continue'

$script:Results = New-Object System.Collections.Generic.List[object]

function Add-Result {
    param([string]$Id, [string]$Name, [bool]$Pass, [string]$Detail, [switch]$Observe)
    $script:Results.Add([pscustomobject]@{
        id = $Id; name = $Name; pass = $Pass; observe = [bool]$Observe; detail = $Detail
    })
    $mark = if ($Pass) { 'PASS' } elseif ($Observe) { 'WARN' } else { 'FAIL' }
    $color = if ($Pass) { 'Green' } elseif ($Observe) { 'Yellow' } else { 'Red' }
    Write-Host ("  [{0}] {1,-6} {2}" -f $mark, $Id, $Name) -ForegroundColor $color
    if ($Detail) { Write-Host ("         {0}" -f $Detail) -ForegroundColor DarkGray }
}

# 容器健康：优先 healthcheck 结果，无 healthcheck 用运行态
function Test-ContainerHealthy([string]$name) {
    $st = & docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' $name 2>$null
    return ($LASTEXITCODE -eq 0 -and $st -eq 'healthy') -or ($st -eq 'running')
}

# 容器内 HTTP（探针在容器里跑，绕开宿主端口发布差异）
function Test-InContainerHttp([string]$container, [string]$url, [string]$expect) {
    $out = & docker exec $container curl -s -m $Timeout -o - "$url" 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $out) { return $false }
    if ($expect) { return ([string]$out -match $expect) }
    return $true
}

# 宿主端口 HTTP（CI 部署位跑在宿主，127.0.0.1 即宿主回环）
function Test-HostHttp([string]$url, [string]$expect) {
    try {
        $r = Invoke-WebRequest $url -UseBasicParsing -TimeoutSec $Timeout
        if ($expect) { return (([string]$r.Content) -match $expect) }
        return ($r.StatusCode -ge 200 -and $r.StatusCode -lt 400)
    } catch { return $false }
}

function Test-HostTcp([int]$port) {
    $c = New-Object Net.Sockets.TcpClient
    try {
        $t = $c.BeginConnect('127.0.0.1', $port, $null, $null)
        if (-not $t.AsyncWaitHandle.WaitOne($Timeout * 1000)) { return $false }
        $c.EndConnect($t)
        return $true
    } catch { return $false } finally { $c.Close() }
}

Write-Host '== mag-stack 冒烟 ==（8 条阻塞 + 3 条观察）' -ForegroundColor Cyan

# S1 核心服务健康
$ok = Test-ContainerHealthy 'mag-server'
Add-Result 'S1' 'mag-server 容器健康' $ok $(if ($ok) { '' } else { 'docker inspect 非 healthy' })

# S2 后端 API（容器内 actuator）
$ok = Test-InContainerHttp 'mag-server' 'http://127.0.0.1:8083/actuator/health' '"status":"UP"'
Add-Result 'S2' '后端 /actuator/health = UP' $ok $(if ($ok) { '' } else { '容器内 8083 探测失败' })

# S3 前端容器健康
$ok = Test-ContainerHealthy 'mag-front'
Add-Result 'S3' 'mag-front 容器健康' $ok $(if ($ok) { '' } else { 'docker inspect 非 healthy' })

# S4 前端页面可达（宿主 8092）
$ok = Test-HostHttp 'http://127.0.0.1:8092/' '<html|<!DOCTYPE|<!doctype'
Add-Result 'S4' '前端页面 8092 = 200' $ok $(if ($ok) { '' } else { '宿主 8092 无 HTML 响应' })

# S5 GeoServer 健康
$ok = Test-ContainerHealthy 'geoserver'
Add-Result 'S5' 'GeoServer 容器健康' $ok $(if ($ok) { '' } else { 'docker inspect 非 healthy' })

# S6 MQTT 可连（宿主 18831 -> 容器 1883）
$ok = Test-HostTcp 18831
Add-Result 'S6' 'MQTT 18831 端口可连' $ok $(if ($ok) { '' } else { 'TCP 握手失败' })

# S7 数据层健康（MySQL + PostGIS + knowledge-db）
$bad = @('ruoyi-mysql', 'mag-postgis', 'mag-knowledge-db') |
    Where-Object { -not (Test-ContainerHealthy $_) }
Add-Result 'S7' '数据层容器健康(MySQL/PostGIS/KnowledgeDB)' (-not $bad) $(if ($bad) { "异常: $($bad -join ',')" } else { '' })

# S8 缓存健康
$ok = Test-ContainerHealthy 'ruoyi-redis'
Add-Result 'S8' 'Redis 容器健康' $ok $(if ($ok) { '' } else { 'docker inspect 非 healthy' })

# ---- 观察项（不阻塞） ----
$ok = Test-HostHttp 'http://127.0.0.1:8090/cicd' ''
Add-Result 'W1' '运维面板 8090/cicd 可达' $ok $(if ($ok) { '' } else { '宿主 8090 无响应(面板未启动?)' }) -Observe

$ok = Test-HostHttp 'http://127.0.0.1:5000/v2/_catalog' ''
Add-Result 'W2' 'registry _catalog 可达' $ok $(if ($ok) { '' } else { '制品通道不可用' }) -Observe

$ok = Test-HostHttp 'http://127.0.0.1:3300/api/v1/version' ''
Add-Result 'W3' 'Gitea API 可达' $ok $(if ($ok) { '' } else { 'CI 通道不可用' }) -Observe

# ---- 汇总 ----
$blocking = @($script:Results | Where-Object { -not $_.observe })
$failed = @($blocking | Where-Object { -not $_.pass })
$warned = @($script:Results | Where-Object { $_.observe -and -not $_.pass })

if ($Json) {
    $script:Results | ConvertTo-Json -Compress
    # JSON 模式把观察项也带出去,调用方自己分级
}

if ($failed.Count -gt 0) {
    Write-Host ("冒烟不通过: {0}/{1} 条阻塞失败{2}" -f $failed.Count, $blocking.Count,
        $(if ($warned.Count) { "，另有 $($warned.Count) 条观察项异常" } else { '' })) -ForegroundColor Red
    exit 1
}
Write-Host ("冒烟通过: 8/8 阻塞全绿{0}" -f $(if ($warned.Count) { "（$($warned.Count) 条观察项异常已记录,不阻塞）" } else { '，观察项全绿' })) -ForegroundColor Green
exit 0
