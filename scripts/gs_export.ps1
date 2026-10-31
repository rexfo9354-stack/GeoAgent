$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$outDir = Join-Path $ROOT 'scripts\gsdata'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$sql1 = "SELECT CONCAT('POLYGON((', lon_min, ' ', lat_min, ', ', lon_max, ' ', lat_min, ', ', lon_max, ' ', lat_max, ', ', lon_min, ' ', lat_max, ', ', lon_min, ' ', lat_min, '))') AS wkt, cell_x, cell_y, covered, sigma_nT, mag_map_id FROM mag_coverage_cell"
$sql2 = "SELECT CONCAT('POINT(', gnss_lon, ' ', gnss_lat, ')') AS wkt, device_id, ts, heading FROM imu_gnss WHERE gnss_lat IS NOT NULL ORDER BY id"

Write-Output "=== export coverage + track (TSV) ==="
$t1 = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -B -e $sql1 'ry-vue' 2>$null
$t2 = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -B -e $sql2 'ry-vue' 2>$null
Write-Output ("  rows: coverage=" + @($t1).Count + " track=" + @($t2).Count)

# TSV -> CSV (wkt field contains commas -> quote it; other fields numeric/timestamp, no commas)
function To-Csv($lines, $header) {
    $res = New-Object System.Collections.Generic.List[string]
    $res.Add($header)
    foreach ($ln in $lines) {
        if (-not $ln) { continue }
        $f = $ln -split "`t"
        if ($f.Count -lt 2) { continue }
        $res.Add(('"{0}",{1}' -f $f[0], (($f[1..($f.Count-1)]) -join ',')))
    }
    return $res
}

$c1 = To-Csv $t1 'wkt,cell_x,cell_y,covered,sigma_nT,map_id'
$c2 = To-Csv $t2 'wkt,device_id,ts,heading'
$enc = New-Object Text.UTF8Encoding($false)
[IO.File]::WriteAllLines((Join-Path $outDir 'mag_coverage.csv'), $c1, $enc)
[IO.File]::WriteAllLines((Join-Path $outDir 'mag_track.csv'), $c2, $enc)
Write-Output ("  csv: coverage=" + $c1.Count + " lines, track=" + $c2.Count + " lines")
Get-ChildItem $outDir | ForEach-Object { "  " + $_.Name + " " + $_.Length + "B" }

Write-Output ""
Write-Output "=== preview ==="
Get-Content (Join-Path $outDir 'mag_coverage.csv') -TotalCount 3 | ForEach-Object { "  $_" }
Get-Content (Join-Path $outDir 'mag_track.csv') -TotalCount 3 | ForEach-Object { "  $_" }
