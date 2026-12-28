# Sentinel Shield PRO releases

The current source version is **1.0.6 (10006)**, a release candidate that has not been published to Google Play.

| Version | Contents | Status |
| --- | --- | --- |
| [1.0.6](1.0.6/README.md) | Google Play listing assets and unsigned inspection report | Current release candidate; no published production binary |
| 1.0.5 | [Debug test APK](SentinelShieldPRO-1.0.5-debug.apk) and [SHA-256 checksum](SHA256SUMS-1.0.5-debug.txt) | Historical debug build for testing only |
| 1.0.0 | [Historical bundle](SentinelShieldPRO-1.0.0-release.aab), [checksum](SHA256SUMS.txt), [build manifest](BUILD_MANIFEST.json), [release notes](RELEASE_NOTES.md), and [verification record](PRODUCTION-VERIFICATION.md) | Archived |

Check [GitHub Releases](https://github.com/MarkoUzelac/Sentinel-shield-pro/releases) for published releases. No GitHub Release had been published when this index was prepared. Production-signed APK and AAB files must not be committed here; follow the [production release checklist](../PRODUCTION_RELEASE_CHECKLIST.md).

To verify the historical debug download:

```bash
cd release
sha256sum -c SHA256SUMS-1.0.5-debug.txt
```

## Historical 1.0.0 records

The unversioned files directly in this directory belong to 1.0.0. They are retained as historical records and must not be used to establish the current production signing identity. The 1.0.0 APK is not present in this repository; its recorded hash remains in the [historical build manifest](BUILD_MANIFEST.json).
