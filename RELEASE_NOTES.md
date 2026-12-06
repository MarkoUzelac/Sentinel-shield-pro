## Sentinel Shield PRO

Defensive Android telemetry for cellular, Wi-Fi, BLE, GNSS, and an on-device WireGuard tunnel. This is not a guarantee against sophisticated spyware or radio attacks. Heuristic findings are investigative indicators, not confirmed proof of surveillance.

### Downloads

| File | What it is |
| --- | --- |
| `SentinelShieldPRO-<version>-release.apk` | Minified release APK signed with the repository upload key |
| `SentinelShieldPRO-<version>-release.aab` | Play App Bundle signed with the same key |
| `SHA256SUMS.txt` | SHA-256 checksums; verify with `sha256sum -c SHA256SUMS.txt` |
| `SIGNING-CERTS.txt` | `apksigner` / `jarsigner` certificate output for the artifacts above |

The debug APK (`SentinelShieldPRO-<version>-debug.apk`) is uploaded as a CI fallback artifact only. It is not attached as the production release. If the signing secrets are missing, CI skips the signed APK and AAB and still succeeds. Do not describe the debug file as a Play-signed build.

### Signing

Signed release builds run only when these GitHub Actions secrets exist:

- `KEYSTORE_BASE64` — base64 of the upload keystore (never commit the `.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD` (for a PKCS12 keystore created by current `keytool`, this is the same value as `STORE_PASSWORD`)
- `KEY_ALIAS`

If any secret is missing, CI skips signing and does not fail the workflow. The signed files are produced only after the four secrets exist. See [VERIFICATION.md](VERIFICATION.md).

### Version

Tag `vX.Y.Z`. CI passes `VERSION_NAME=X.Y.Z` and `VERSION_CODE=X*10000+Y*100+Z`. `applicationId` stays `com.aistudio.sentinelshield.prosec`.

### Firebase

Firebase AI Logic is optional. The project builds with `MissingGoogleServicesStrategy.WARN` when `app/google-services.json` is absent. Copy `app/google-services.json.example` to enable it. Do not commit the real file.

Android 7.0+ (API 24), targets API 36.
