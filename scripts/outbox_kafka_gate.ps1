# outbox_kafka_gate.ps1 - Kafka go/no-go from Outbox Prometheus gauges
# GO candidate if (instant sample; confirm 15m+ in prod):
#   backlog sum > 2000  OR  oldest_pending_age > 600s
# else NO-GO: keep table Outbox + Workers.
# Usage: powershell -File scripts/outbox_kafka_gate.ps1
$ErrorActionPreference = 'SilentlyContinue'
$url = 'http://127.0.0.1:8083/actuator/prometheus'
try {
    $raw = (Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 8).Content
} catch {
    Write-Output ("RESULT: UNKNOWN (cannot scrape {0}: {1})" -f $url, $_.Exception.Message)
    exit 2
}

function GaugeSum([string]$name) {
    $sum = 0.0
    foreach ($line in ($raw -split "`n")) {
        if ($line -match "^$name\{" -or $line -match "^$name ") {
            if ($line -match 'NaN') { continue }
            if ($line -match '\s([0-9.]+)\s*$') { $sum += [double]$Matches[1] }
        }
    }
    return $sum
}

$backlog = GaugeSum 'mag_outbox_backlog'
$dead = GaugeSum 'mag_outbox_dead_letter'
$stale = GaugeSum 'mag_outbox_stale_accepted'
$dup = GaugeSum 'mag_outbox_duplicate_command_id'
$age = GaugeSum 'mag_outbox_oldest_pending_age_seconds'

Write-Output ("backlog={0} dead_letter={1} stale_accepted={2} dup_command_id={3} oldest_age_sum={4}" -f $backlog, $dead, $stale, $dup, $age)

$reasons = @()
if ($backlog -gt 2000) { $reasons += ("backlog={0}>2000" -f $backlog) }
if ($age -gt 600) { $reasons += ("oldest_age={0}>600s" -f $age) }
if ($reasons.Count -gt 0) {
    Write-Output ("RESULT: KAFKA GO CANDIDATE - {0}" -f ($reasons -join '; '))
    Write-Output '  Next: confirm sustained 15m+ before introducing a bus'
    exit 0
}

Write-Output 'RESULT: KAFKA NO-GO - Outbox+Worker enough; keep current architecture'
if ($dead -gt 0 -or $stale -gt 0 -or $dup -gt 0) {
    Write-Output ("  note: dead={0} stale={1} dup={2} - fix these first, do not add Kafka" -f $dead, $stale, $dup)
}
exit 0
