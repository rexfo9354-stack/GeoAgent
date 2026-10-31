$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$outDir = Join-Path $ROOT 'scripts\gsdata'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$sqlPoly = @"
SELECT ST_AsText(ST_GeomFromGeoJSON(CAST(geometry AS CHAR))) AS wkt,
       IFNULL(code, CONCAT('obj-', id)) AS code,
       obj_type AS obj_type,
       id AS mysql_id
FROM spatial_object
WHERE status <> 'deleted' AND geometry IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(geometry, '$.type')) IN ('Polygon','MultiPolygon')
"@
$sqlLine = @"
SELECT ST_AsText(ST_GeomFromGeoJSON(CAST(geometry AS CHAR))) AS wkt,
       IFNULL(code, CONCAT('obj-', id)) AS code,
       obj_type AS obj_type,
       id AS mysql_id
FROM spatial_object
WHERE status <> 'deleted' AND geometry IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(geometry, '$.type')) IN ('LineString','MultiLineString')
"@
$sqlPt = @"
SELECT ST_AsText(ST_GeomFromGeoJSON(CAST(geometry AS CHAR))) AS wkt,
       IFNULL(code, CONCAT('obj-', id)) AS code,
       obj_type AS obj_type,
       id AS mysql_id
FROM spatial_object
WHERE status <> 'deleted' AND geometry IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(geometry, '$.type')) IN ('Point','MultiPoint')
"@

Write-Output "=== export spatial_object (WKT from GeoJSON) ==="
$tPoly = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -B -e $sqlPoly 'ry-vue' 2>$null
$tLine = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -B -e $sqlLine 'ry-vue' 2>$null
$tPt = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -B -e $sqlPt 'ry-vue' 2>$null
Write-Output ("  rows poly=" + @($tPoly).Count + " line=" + @($tLine).Count + " point=" + @($tPt).Count)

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

$enc = New-Object Text.UTF8Encoding($false)
$c1 = To-Csv $tPoly 'wkt,code,obj_type,mysql_id'
$c2 = To-Csv $tLine 'wkt,code,obj_type,mysql_id'
$c3 = To-Csv $tPt 'wkt,code,obj_type,mysql_id'
[IO.File]::WriteAllLines((Join-Path $outDir 'mag_spatial_poly.csv'), $c1, $enc)
[IO.File]::WriteAllLines((Join-Path $outDir 'mag_spatial_line.csv'), $c2, $enc)
[IO.File]::WriteAllLines((Join-Path $outDir 'mag_spatial_pt.csv'), $c3, $enc)
Get-Content (Join-Path $outDir 'mag_spatial_poly.csv') -TotalCount 2 | ForEach-Object { "  poly $_" }
Get-Content (Join-Path $outDir 'mag_spatial_pt.csv') -TotalCount 2 | ForEach-Object { "  pt   $_" }
