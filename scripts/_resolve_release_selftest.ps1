$path = Join-Path $PSScriptRoot 'resolve_release_services.ps1'
$tokens = $null
$errs = $null
[void][System.Management.Automation.Language.Parser]::ParseFile($path, [ref]$tokens, [ref]$errs)
if (-not $errs -or $errs.Count -eq 0) { Write-Output 'parse ok'; exit 0 }
foreach ($e in $errs) {
    Write-Output ("line={0} col={1} msg={2}" -f $e.Extent.StartLineNumber, $e.Extent.StartColumnNumber, $e.Message)
    Write-Output ("text=" + $e.Extent.Text)
}
