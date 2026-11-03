# gen_front_tls.ps1 — 生成 mag-front 自签证书（构建 Dockerfile.mag-front 前置）
# Usage: powershell -File scripts/gen_front_tls.ps1
$ErrorActionPreference = 'Stop'
$out = Join-Path $PSScriptRoot 'nginx\certs'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$py = @'
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from datetime import datetime, timedelta, timezone
import ipaddress, pathlib, sys
out = pathlib.Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
name = x509.Name([
    x509.NameAttribute(NameOID.COUNTRY_NAME, "CN"),
    x509.NameAttribute(NameOID.ORGANIZATION_NAME, "MAG Platform"),
    x509.NameAttribute(NameOID.COMMON_NAME, "mag-local"),
])
cert = (
    x509.CertificateBuilder()
    .subject_name(name).issuer_name(name)
    .public_key(key.public_key())
    .serial_number(x509.random_serial_number())
    .not_valid_before(datetime.now(timezone.utc) - timedelta(minutes=1))
    .not_valid_after(datetime.now(timezone.utc) + timedelta(days=825))
    .add_extension(x509.SubjectAlternativeName([
        x509.DNSName("mag-local"), x509.DNSName("localhost"),
        x509.IPAddress(ipaddress.IPv4Address("127.0.0.1")),
    ]), critical=False)
    .sign(key, hashes.SHA256())
)
(out / "mag.key").write_bytes(key.private_bytes(
    serialization.Encoding.PEM, serialization.PrivateFormat.TraditionalOpenSSL,
    serialization.NoEncryption()))
(out / "mag.crt").write_bytes(cert.public_bytes(serialization.Encoding.PEM))
print("OK", out / "mag.crt", out / "mag.key")
'@
# EAP=Stop 下 native stderr 即使 2>$null 也会终止脚本(run#164),必须降级调用。
# 另外：宿主/runner 的 PATH 上未必有 python（本机只有 wework 会话注入的那份），
# 直接 `python ...` 会抛 CommandNotFoundException 并让整个部署挂掉（run#52/#53），
# 所以先探测解释器，找不到就当作「不可用」直接走 openssl 兜底，而不是让它抛错。
function Resolve-PythonCmd {
    foreach ($n in @($env:MAG_PYTHON, 'python', 'python3', 'py')) {
        if (-not $n) { continue }
        $c = Get-Command $n -ErrorAction SilentlyContinue
        if ($c) {
            if ($n -eq 'py') { return @{ Exe = $c.Source; Pre = @('-3') } }
            return @{ Exe = $c.Source; Pre = @() }
        }
    }
    return $null
}

$pyCmd = Resolve-PythonCmd
$pyRc = 1
if ($pyCmd) {
    $eapSave = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & $pyCmd.Exe @($pyCmd.Pre) -c $py $out 2>$null
        $pyRc = $LASTEXITCODE
    } catch {
        $pyRc = 1
    } finally { $ErrorActionPreference = $eapSave }
} else {
    Write-Host '宿主 PATH 无 python,直接改用 openssl 生成…' -ForegroundColor Yellow
}
if ($pyRc -ne 0) {
    # 兜底：宿主 python 没有 cryptography 时用 Git for Windows 自带的 openssl。
    # CI 干净环境里这条才是主路径（run#156 复盘：certs 不入库，构建前必须能自给自足）。
    Write-Host 'python cryptography 不可用,改用 openssl 生成…' -ForegroundColor Yellow
    $openssl = (Get-Command openssl -ErrorAction SilentlyContinue).Source
    if (-not $openssl) {
        $cand = 'D:\ProgramFiles\Git\usr\bin\openssl.exe', 'C:\Program Files\Git\usr\bin\openssl.exe'
        $openssl = @($cand | Where-Object { Test-Path $_ })[0]
    }
    if (-not $openssl) { throw 'gen_front_tls: 无 python cryptography 也无 openssl' }
    $eapSave2 = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & $openssl req -x509 -newkey rsa:2048 -sha256 -days 825 -nodes `
            -keyout (Join-Path $out 'mag.key') -out (Join-Path $out 'mag.crt') `
            -subj '/C=CN/O=MAG Platform/CN=mag-local' `
            -addext 'subjectAltName=DNS:mag-local,DNS:localhost,IP:127.0.0.1' 2>$null
        $oRc = $LASTEXITCODE
    } finally { $ErrorActionPreference = $eapSave2 }
    if ($oRc -ne 0) { throw 'gen_front_tls: openssl 失败' }
    Write-Host "OK(openssl)" (Join-Path $out 'mag.crt') (Join-Path $out 'mag.key')
    exit 0
}
