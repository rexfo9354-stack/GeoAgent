"""Loads script/docker/.env into os.environ (existing variables win). No literal fallbacks.

Usage in a script anywhere under the repo tree:
    import sys
    from pathlib import Path
    _ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
    sys.path.insert(0, str(_ROOT / "scripts"))
    from magenv import require
    DB_PASS = require("MAG_DB_PASSWORD")
"""
import os
import re
from pathlib import Path

_ENV_FILE = Path(__file__).resolve().parent.parent / "script" / "docker" / ".env"
_LOADED = False


def load():
    global _LOADED
    if _LOADED:
        return
    if not _ENV_FILE.exists():
        raise RuntimeError(f"missing {_ENV_FILE} (copy script/docker/.env.example and fill it in)")
    for line in _ENV_FILE.read_text(encoding="utf-8").splitlines():
        m = re.match(r"^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$", line)
        if m:
            os.environ.setdefault(m.group(1), m.group(2).strip())
    _LOADED = True


def require(name):
    load()
    value = os.environ.get(name, "")
    if not value:
        raise RuntimeError(f"{name} is not set (see script/docker/.env)")
    return value
