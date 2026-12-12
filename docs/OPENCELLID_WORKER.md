# OpenCellID Worker integration

## Architecture

Sentinel Shield PRO resolves cell-tower coordinates through the Cloudflare Worker:

https://sentinel-opencellid-api.nexora-global.workers.dev/v1/cell/lookup

The Android client sends cell identifiers and a Firebase App Check token in the X-Firebase-AppCheck header. The Worker verifies the token against Firebase App Check public JWKS, checks the Firebase project issuer/audience and the Sentinel Shield PRO Android App ID, then calls OpenCellID.

The OpenCellID API key is stored as a Cloudflare Worker secret named OPENCELLID_API_KEY. It is not compiled into BuildConfig, included in the APK, written to logs, or returned to the Android client.

A user-entered local OpenCellID key remains available as an explicit device-local override. When no local override exists, the app uses the App Check protected Worker.

## GitHub Actions configuration

The Worker deployment workflow is .github/workflows/deploy-opencellid-worker.yml. It requires these repository Actions secrets:

| Secret | Purpose |
|---|---|
| CLOUDFLARE_API_TOKEN | Scoped Cloudflare API token with Workers Scripts write access |
| OPENCELLID_API_KEY | OpenCellID credential; deployed as a Cloudflare Worker secret |
| FIREBASE_CONFIG_JSON | Firebase Android configuration; used to extract the project number and Android App ID |

The Android CI, TEST Build, and production release workflows also use FIREBASE_CONFIG_JSON and FIREBASE_RECAPTCHA_SITE_KEY. The reCAPTCHA site key is injected as the Android recaptcha_site_key resource at build time; it is not hard-coded in the repository.

The Cloudflare account ID is a non-secret workflow setting. The deployment script uploads the Worker, binds the Firebase project/app identifiers, stores the OpenCellID key as a Worker secret, and enables the workers.dev endpoint.

## Error handling

The Worker rejects missing or invalid App Check tokens, malformed cell parameters, unsupported radio values, missing server-side OpenCellID configuration, upstream rate limits, and upstream failures. The Android client preserves these conditions as explicit status values; it must not fabricate tower coordinates.

## Validation state

Source and workflow configuration are committed to the feature branch. Deployment, App Check token verification against the real Firebase project, upstream OpenCellID lookup, Android compilation, unit tests, lint, and physical-device behavior remain unverified until GitHub Actions runners execute and the endpoint is exercised. Do not treat this document or a successful file upload as a production release.
