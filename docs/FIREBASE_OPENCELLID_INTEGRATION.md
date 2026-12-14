# Sentinel Shield PRO — Firebase and OpenCellID integration

## Firebase Android configuration

The Android package ID is com.uzylabs.sentinelshield.prosec.

GitHub Actions uses these repository secrets:

- FIREBASE_RECAPTCHA_SITE_KEY: reCAPTCHA Enterprise site key used by the release App Check provider. This is client-side site-key configuration and is compiled into the Android string resource recaptcha_site_key at build time.
- FIREBASE_CONFIG_JSON: complete contents of the Firebase Android google-services.json file for the package above.

The workflows restore FIREBASE_CONFIG_JSON to app/google-services.json only inside the ephemeral runner. They validate the project ID, package ID, and presence of a non-placeholder Firebase API key without printing the file. The file is not committed to the source repository.

Android CI and TEST Build remain buildable when the Firebase JSON is absent; they emit a notice and Firebase initialization is skipped by the app. The signed production release workflow fails closed unless both Firebase configuration values are available.

### Firebase App Check behavior

- Debug builds use the Firebase App Check debug provider.
- Release builds use the configured reCAPTCHA Enterprise provider when recaptcha_site_key is non-empty.
- The OpenCellID Worker verifies Firebase App Check JWT signature, issuer, audience, expiry, and the expected Android App ID before forwarding a lookup.
- Do not enable Firebase App Check enforcement for other Firebase services until valid app tokens are observed in Firebase metrics for those services.
- Do not put Firebase service-account private keys in the Android app or in google-services.json.

## OpenCellID proxy

The Android client now supports two lookup paths:

1. External tower lookups are disabled by default. The user must explicitly enable **Allow external tower lookup** in Settings; the choice is stored in device-local DataStore and can be revoked at any time.
2. After consent, an explicitly user-entered, device-local OpenCellID key can be used as an override.
3. After consent and when no local key is configured, the app requests a Firebase App Check token and calls the Cloudflare Worker endpoint:
   https://sentinel-opencellid-api.nexora-global.workers.dev/v1/cell/lookup

The lookup payload contains MCC, MNC, TAC/LAC, Cell ID and radio technology. It does **not** contain the device GPS coordinates or SIM/subscriber identifiers. Without explicit consent, neither the Worker nor the OpenCellID API is contacted; previously cached tower records remain on-device.

The Worker source is in workers/opencellid/worker.js. It validates cell parameters, verifies the Firebase App Check token, calls OpenCellID using the server-side secret, validates returned coordinates, and returns only the location fields required by the app. The OpenCellID credential is never compiled into BuildConfig or included in the APK.

### GitHub Actions Worker deployment

The workflow .github/workflows/deploy-opencellid-worker.yml deploys the Worker, binds the Firebase project number and Android App ID from FIREBASE_CONFIG_JSON, stores OPENCELLID_API_KEY as a Cloudflare Worker secret, and enables the workers.dev endpoint.

Required repository Actions secrets:

- CLOUDFLARE_API_TOKEN — Cloudflare API token scoped to the Sentinel account with Workers Scripts write permissions.
- OPENCELLID_API_KEY — OpenCellID API token.
- FIREBASE_CONFIG_JSON — Firebase Android configuration for the exact package ID above.

The Android CI, TEST Build, and production release workflows additionally use FIREBASE_RECAPTCHA_SITE_KEY. The Cloudflare account ID is a non-secret workflow setting.

The Worker is not considered live until the deployment workflow completes successfully, the secret binding is present, and an App Check-protected end-to-end OpenCellID lookup returns validated coordinates.

## Current validation state

The Worker source, deployment script, workflow, and Android client integration are committed to the PR #17 feature branch. GitHub Actions runs for PR #17 still fail before visible job steps; no Gradle build, tests, lint, CodeQL, or Worker deployment has been verified. Secret values are not readable through the connected GitHub integration, so their presence and validity cannot be independently confirmed from this audit.

Do not publish a production APK/AAB or update the public download page until CI, Worker deployment, Firebase App Check, Android hardware tests, and signing identity checks pass.

## Release gates

1. Confirm CLOUDFLARE_API_TOKEN exists in repository Actions secrets; do not share its value.
2. Confirm OPENCELLID_API_KEY, FIREBASE_CONFIG_JSON, and FIREBASE_RECAPTCHA_SITE_KEY are configured under their exact names; do not share their values.
3. Restore GitHub Actions runner execution and run Android CI, TEST Build, and CodeQL.
4. Run the Worker deployment workflow and verify its health and App Check-protected lookup.
5. Verify Firebase App Check release initialization on a physical Android device.
6. Resolve the production signing-certificate identity mismatch and verify update compatibility.
7. Pass physical-device Radar, SIM/Cell ID, RF Band Scanner, BLE/Wi-Fi, and lifecycle tests before release.
