# Phase-1 smoke: health / login / me / bad password / logout / 401
$ErrorActionPreference = 'Stop'
$base = 'http://127.0.0.1:8083'

function Post-Json($path, $json, $token) {
    $headers = @{ 'Content-Type' = 'application/json' }
    if ($token) { $headers['Authorization'] = $token }
    return Invoke-RestMethod -Uri ($base + $path) -Method Post -Headers $headers -Body $json
}

$health = Invoke-RestMethod -Uri ($base + '/actuator/health')
Write-Output ('health.status=' + $health.status)
if ($health.status -ne 'UP') { throw 'health is not UP' }

$login = Post-Json '/auth/login' '{"username":"admin","password":"admin123"}' $null
Write-Output ('login.code=' + $login.code)
if ($login.code -ne 200) { throw 'login failed' }
$token = $login.data.access_token
Write-Output ('token.len=' + $token.Length)

$me = Invoke-RestMethod -Uri ($base + '/auth/me') -Headers @{ 'Authorization' = $token }
Write-Output ('me.user=' + $me.data.userName + ' roles=' + ($me.data.roles -join ','))
if ($me.data.userName -ne 'admin') { throw 'me.userName mismatch' }

$bad = Post-Json '/auth/login' '{"username":"admin","password":"wrong-pass"}' $null
Write-Output ('badlogin.code=' + $bad.code)
if ($bad.code -eq 200) { throw 'wrong password should fail' }

$anon = Invoke-RestMethod -Uri ($base + '/auth/me')
Write-Output ('anon.code=' + $anon.code)
if ($anon.code -ne 401) { throw 'anon should be 401' }

$out = Post-Json '/auth/logout' '{}' $token
Write-Output ('logout.code=' + $out.code)

$after = Invoke-RestMethod -Uri ($base + '/auth/me') -Headers @{ 'Authorization' = $token }
Write-Output ('afterlogout.code=' + $after.code)
if ($after.code -ne 401) { throw 'token should be invalid after logout' }

Write-Output 'SMOKE_OK'