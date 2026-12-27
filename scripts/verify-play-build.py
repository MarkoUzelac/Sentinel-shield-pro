#!/usr/bin/env python3
"""Check local release outputs before staging them. This script never uploads a file."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import xml.etree.ElementTree as ET
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.uzylabs.sentinelshield.prosec"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def run(*args):
    return subprocess.check_output(args, text=True, cwd=ROOT).strip()


def source_revision(apk, aab):
    # AGP moves APK root entries under base/root in an Android App Bundle.
    path = "META-INF/version-control-info.textproto"
    with ZipFile(apk) as package, ZipFile(aab) as bundle:
        info = package.read(path)
        require(info == bundle.read("base/root/" + path), "APK and bundle source revisions differ")
    revision = re.search(rb'revision: "([a-f0-9]{40})"', info)
    require(revision, "Missing release source revision")
    return revision.group(1).decode("ascii")


def check_native_libraries(archive, prefix):
    """ELF64 little-endian LOAD alignment is independent of APK ZIP alignment."""
    libraries = {}
    with ZipFile(archive) as z:
        require(z.testzip() is None, f"Invalid ZIP entry in {archive.name}")
        require(z.read(prefix + "assets/privacy.html") == (ROOT / "site/legal/privacy.html").read_bytes(),
                "Packaged privacy policy differs from the website")
        for name in z.namelist():
            if not name.startswith((prefix + "lib/arm64-v8a/", prefix + "lib/x86_64/")) or not name.endswith(".so"):
                continue
            data = z.read(name)
            require(data[:6] == b"\x7fELF\x02\x01", f"Invalid ELF64 library: {name}")
            start = struct.unpack_from("<Q", data, 32)[0]
            size, count = struct.unpack_from("<HH", data, 54)
            loads = [struct.unpack_from("<Q", data, pos + 48)[0]
                     for pos in range(start, start + count * size, size)
                     if struct.unpack_from("<I", data, pos)[0] == 1]
            require(loads and min(loads) >= 16384, f"16 KB LOAD alignment failed: {name}")
            libraries[name.removeprefix(prefix)] = min(loads)
    require(any(n.startswith("lib/arm64-v8a/") for n in libraries), "Missing ARM64 libraries")
    return libraries


def check_manifest(root, version, code):
    require(root.get("package") == PACKAGE and root.get(ANDROID + "versionCode") == code
            and root.get(ANDROID + "versionName") == version, "Bundle identity mismatch")
    sdk = root.find("uses-sdk")
    require(sdk.get(ANDROID + "minSdkVersion") == "24" and sdk.get(ANDROID + "targetSdkVersion") == "36",
            "Unexpected Android SDK range")
    app = root.find("application")
    require(app.get(ANDROID + "debuggable", "false") == "false", "Debug bundle")
    for flag in ("allowBackup", "usesCleartextTraffic"):
        require(app.get(ANDROID + flag) == "false", f"Expected {flag}=false")
    services = {s.get(ANDROID + "name"): s for s in app.findall("service")}
    vpn = services.get("com.wireguard.android.backend.GoBackend$VpnService")
    require(vpn is not None and vpn.get(ANDROID + "exported") == "false"
            and vpn.get(ANDROID + "permission") == "android.permission.BIND_VPN_SERVICE",
            "Missing VPN service binding permission")
    return sorted(p.get(ANDROID + "name") for p in root.findall("uses-permission"))


def check_signing(apk, aab, tools, signed):
    if not signed:
        check = subprocess.run([tools / "apksigner", "verify", apk], capture_output=True)
        require(check.returncode != 0 and "jar is unsigned" in run("jarsigner", "-verify", aab),
                "Expected unsigned inspection outputs")
        return
    pin = re.sub(r"[\s:]", "", os.environ.get("EXPECTED_CERT_SHA256", "")).lower()
    require(re.fullmatch("[0-9a-f]{64}", pin), "Set EXPECTED_CERT_SHA256 to the approved upload certificate")
    apk_info = run(tools / "apksigner", "verify", "--print-certs", apk)
    apk_certs = re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", apk_info)
    require([x.lower() for x in apk_certs] == [pin], "APK signer mismatch")
    evidence = run("jarsigner", "-verify", "-certs", aab)
    require("jar verified." in evidence and "unsigned entries" not in evidence, "Bundle signature failed")
    cert = run("keytool", "-printcert", "-jarfile", aab)
    digests = re.findall(r"SHA256:\s*([0-9A-Fa-f:]+)", cert)
    require([x.replace(":", "").lower() for x in digests] == [pin], "AAB signer mismatch")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("unsigned", "signed"))
    parser.add_argument("version")
    args = parser.parse_args()
    code = run("bash", "scripts/android-version-code.sh", args.version)
    signed = args.mode == "signed"
    outputs = ROOT / "app/build/outputs"
    apk = outputs / ("apk/release/app-release.apk" if signed else "unsignedCandidate/app-release-unsigned.apk")
    aab = outputs / ("bundle/release/app-release.aab" if signed else "unsignedCandidate/app-release-unsigned.aab")
    sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    require(sdk and os.environ.get("BUNDLETOOL_JAR"), "Set ANDROID_HOME and BUNDLETOOL_JAR")
    tools = Path(sdk) / "build-tools" / os.environ.get("BUILD_TOOLS_VERSION", "36.0.0")
    bundletool = ["java", "-jar", os.environ["BUNDLETOOL_JAR"]]
    os.environ["LC_ALL"] = "C"
    badging = run(tools / "aapt", "dump", "badging", apk)
    require(f"package: name='{PACKAGE}' versionCode='{code}' versionName='{args.version}'" in badging
            and "application-debuggable" not in badging, "Wrong APK identity or debug APK")
    run(tools / "zipalign", "-c", "-P", "16", "4", apk)
    run(*bundletool, "validate", f"--bundle={aab}")
    manifest = ET.fromstring(run(*bundletool, "dump", "manifest", "--module=base", f"--bundle={aab}"))
    permissions = check_manifest(manifest, args.version, code)
    config = json.loads(run(*bundletool, "dump", "config", f"--bundle={aab}"))
    require(config["optimizations"]["uncompressNativeLibraries"]["alignment"] == "PAGE_ALIGNMENT_16K",
            "Bundle does not request 16 KB alignment")
    libraries = check_native_libraries(aab, "base/")
    require(libraries == check_native_libraries(apk, ""), "APK/AAB native library sets differ")
    check_signing(apk, aab, tools, signed)

    revision = source_revision(apk, aab)
    os.umask(0o077)
    folder = ROOT / "release" / args.version / args.mode
    folder.mkdir(parents=True, exist_ok=True)
    digests = {}
    for artifact in (apk, aab):
        name = f"SentinelShieldPRO-{args.version}-release-{args.mode}{artifact.suffix}"
        destination = folder / name
        shutil.copyfile(artifact, destination)
        with destination.open("rb") as stream:
            digests[name] = hashlib.file_digest(stream, "sha256").hexdigest()
    report = {
        "package": PACKAGE, "versionName": args.version, "versionCode": int(code),
        "sourceRevision": revision,
        "signing": "verified against upload certificate" if signed else "UNSIGNED - inspection only",
        "minSdk": 24, "targetSdk": 36, "debuggable": False, "bundletool": run(*bundletool, "version"),
        "permissions": permissions, "nativeLoadAlignment": libraries, "sha256": digests,
    }
    (folder / "BUILD-REPORT.json").write_text(json.dumps(report, indent=2) + "\n")
    (folder / "SHA256SUMS.txt").write_text("".join(f"{h}  {n}\n" for n, h in digests.items()))
    print(f"Verified {PACKAGE} {args.version} ({code}): {report['signing']}. Staged {folder.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
