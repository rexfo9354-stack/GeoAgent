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
python -c $py $out
if ($LASTEXITCODE -ne 0) { throw 'gen_front_tls failed (need: pip install cryptography)' }
