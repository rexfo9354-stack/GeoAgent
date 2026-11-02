# deploy_alert.ps1 - deploy failure/cancel alert to fixed host location
# Called by ci.yml deploy job's if: failure() / if: cancelled() fallback steps.
# Purpose: CI cleans up the temp workspace after failure, so deploy_history.jsonl may be lost;
#          persist the failure scene to a fixed host location that never gets cleaned.
param(
    [string]$Status = 'failure',
    [string]$Version = 'unknown',
    [string]$Reason = ''
)

# 关键：告警是"尽力而为"的兜底，绝不能因为写文件失败而让整个 job 再失败一次。
# 因此这里不用 $ErrorActionPreference='Stop'，而是逐项容错。
$ErrorActionPreference = 'Continue'

$StatusDir = 'C:\ProgramData\mag-act-runner\deploy_status'
try {
    if (-not (Test-Path $StatusDir)) {
        New-Item -ItemType Directory -Path $StatusDir -Force | Out-Null
    }
} catch { }

$ts  = Get-Date -Format 'yyyy-MM-dd HH:mm:ss zzz'
$iso = Get-Date -Format 'yyyyMMdd_HHmmss'

$body = @(
    "status  : $Status"
    "version : $Version"
    "time    : $ts"
    "reason  : $Reason"
)

# 1) 按时间戳归档（每次失败一条独立文件，永不覆盖、可回溯；ls -t fail_*.txt 即最近失败）
try {
    Set-Content -Path (Join-Path $StatusDir ("fail_{0}_{1}.txt" -f $iso, $Status)) -Value $body -Encoding UTF8
} catch { }

Write-Host "deploy alert recorded: status=$Status version=$Version"
exit 0
