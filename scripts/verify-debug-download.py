#!/usr/bin/env python3
"""Check that committed debug APK metadata matches the actual APK."""
from pathlib import Path
import hashlib
import sys

root = Path(__file__).resolve().parents[1]
apk = root / "release" / "SentinelShieldPRO-1.0.5-debug.apk"
if not apk.is_file():
    sys.exit(f"Missing APK: {apk.relative_to(root)}")

digest = hashlib.sha256()
with apk.open("rb") as f:
    for chunk in iter(lambda: f.read(1024 * 1024), b""):
        digest.update(chunk)
sha = digest.hexdigest()
size = f"{apk.stat().st_size:,} bytes"
errors = []

sums = root / "release" / "SHA256SUMS-1.0.5-debug.txt"
if sums.read_text(encoding="utf-8").strip() != f"{sha}  {apk.name}":
    errors.append(f"{sums.relative_to(root)} does not match the APK")

for name in ("README.md", "docs/DOWNLOAD.md", "download.html", "docs/download.html"):
    text = (root / name).read_text(encoding="utf-8")
    if sha not in text:
        errors.append(f"{name} is missing the current APK SHA-256")
    if size not in text:
        errors.append(f"{name} is missing the current APK size ({size})")

for name in ("README.md", "docs/DOWNLOAD.md", "download.html", "docs/download.html",
             "release/SHA256SUMS-1.0.5-debug.txt"):
    text = (root / name).read_text(encoding="utf-8")
    for stale in ("68193ba9e2cc170e6d0795f0168ccd0a71f522b20c67cd6260d20c8feda301e9",
                  "ac9c951f05cc87c1959f2f8d4d790ff58517e0eb8bfb20ac7400099b83e058ea",
                  "89,752,206"):
        if stale in text:
            errors.append(f"{name} contains stale APK metadata: {stale}")

if errors:
    sys.exit("\n".join(errors))
print(f"APK metadata matches: {apk.name}, {size}, SHA-256 {sha}")
