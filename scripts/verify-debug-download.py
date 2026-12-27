#!/usr/bin/env python3
"""Verify the downloadable debug build independently of the next source version."""
import hashlib
from pathlib import Path

root = Path(__file__).resolve().parents[1]
apk = root / "release/SentinelShieldPRO-1.0.5-debug.apk"
with apk.open("rb") as stream:
    sha = hashlib.file_digest(stream, "sha256").hexdigest()
size = f"{apk.stat().st_size:,} bytes"
checksum = apk.with_name("SHA256SUMS-1.0.5-debug.txt")
if checksum.read_text().strip() != f"{sha}  {apk.name}":
    raise SystemExit(f"{checksum.name} does not match {apk.name}")

for page in ("README.md", "docs/DOWNLOAD.md", "download.html", "docs/download.html"):
    text = (root / page).read_text(encoding="utf-8")
    if not all(value in text for value in (apk.name, sha, size)):
        raise SystemExit(f"{page}: check APK name, SHA-256 and size against {apk.name}")
print(f"Verified {apk.name} and download metadata")
