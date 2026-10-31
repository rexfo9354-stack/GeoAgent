$ErrorActionPreference = 'Stop'
$ROOT = (Get-Location).Path
$files = @(
  'scripts\gs_dbg.ps1','scripts\gs_check.py','scripts\gs_persist.ps1','scripts\gs_final_evidence.ps1',
  'scripts\gs_publish_spatial_shp.py','scripts\gs_publish_postgis.py','scripts\gs_publish.py',
  'scripts\gs_verify.ps1','scripts\gs_sync_mysql_shapefile.ps1','scripts\start_geoserver.ps1','scripts\start_all.ps1',
  'sql\sync-prototype-docker.ps1','scripts\final_verify.ps1','scripts\final_verify2.ps1','sql\fix-encoding-docker.ps1',
  'scripts\gs_export.ps1','scripts\gs_export_spatial.ps1','scripts\mysql_tables.ps1','scripts\mysql_sample.ps1',
  'scripts\mysql_geo.ps1','scripts\gs_sync_postgis.py'
)
foreach ($rel in $files) {
    $f = Join-Path $ROOT $rel
    if (-not (Test-Path $f)) { Write-Output "  SKIP missing: $rel"; continue }
    $t = [IO.File]::ReadAllText($f)
    $geo = $env:MAG_GEOSERVER_PASSWORD
    if (-not $geo) { throw 'MAG_GEOSERVER_PASSWORD is not set' }
    $t2 = $t.Replace('geoserver123', $geo).Replace('-proot', '-pMagDB@2026').Replace('admin:geoserver123', "admin:$geo")
    if ($t2 -ne $t) {
        [IO.File]::WriteAllText($f, $t2, [Text.Encoding]::UTF8)
        Write-Output "  updated: $rel"
    }
}
Write-Output '--- leftover scan (expect none in scripts/sql) ---'
Get-ChildItem (Join-Path $ROOT 'scripts'),(Join-Path $ROOT 'sql') -Recurse -File -Include *.ps1,*.py | Select-String -Pattern 'geoserver123|-proot' -List | ForEach-Object { "  LEFTOVER: $($_.Path)" }