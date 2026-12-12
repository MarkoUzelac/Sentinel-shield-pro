# Sentinel Shield PRO — Firebase and OpenCellID integration

## Firebase Android configuration

The Android package ID is `com.uzylabs.sentinelshield.prosec`.

GitHub Actions reads the following repository Actions secrets:

- `FIREBASE_RECAPTCHA_SITE_KEY`: reCAPTCHA Enterprise site key used by the release App Check provider. This is client-side site-key configuration and is compiled into the Android string resource `recaptcha_site_key`; it is not a service-account credential.
- `FIREBASE_CONFIG_JSON`: the complete contents of the Firebase Android `google-services.json` file for the package above.

The workflows restore `FIREBASE_CONFIG_JSON` to `app/google-services.json` only inside the ephemeral runner. They validate the project ID, package ID, and presence of a non-placeholder Firebase API key without printing the file. The file is not committed to the source repository and is not included in CI logs.

Android CI and TEST Build remain buildable when the Firebase JSON is absent; they emit a notice and Firebase initialization is skipped by the app. The signed production release workflow fails closed unless both Firebase configuration values are available.

### Firebase App Check behavior

- Debug builds use the Firebase App Check debug provider.
- Release builds use the configured reCAPTCHA Enterprise provider when `recaptcha_site_key` is non-empty.
- Do not enable Firebase App Check enforcement until valid app tokens are observed in Firebase metrics for the services the app actually uses.
- Do not put Firebase service-account private keys in the Android app or in `google-services.json`.

## OpenCellID status

OpenCellID is currently **not configured in GitHub Actions** because no `OPENCELLID_API_KEY` was supplied.

The Android app already supports an API key entered through its in-app OpenCellID settings and reports `API_KEY_REQUIRED` when no effective key is available. Without a valid key, the app must not fabricate cell-tower coordinates; cached verified results may still be displayed with their recorded provenance.

Do not inject an OpenCellID API token into Android `BuildConfig` as a production secret: values compiled into an APK can be extracted. The preferred production design is a Cloudflare Worker proxy with `OPENCELLID_API_KEY` stored as a Worker secret, request validation/rate limiting, and the Android app calling the Worker endpoint. That proxy is not considered live until the user supplies a valid OpenCellID token, the Worker is deployed, and an end-to-end lookup is verified.

## Release gates

Before publishing a production APK/AAB:

1. Configure `FIREBASE_RECAPTCHA_SITE_KEY` and `FIREBASE_CONFIG_JSON` in repository Actions secrets.
2. Confirm Firebase configuration belongs to package `com.uzylabs.sentinelshield.prosec`.
3. Run Android CI, TEST Build, unit tests, and lint successfully.
4. Verify App Check release initialization on a physical device.
5. Resolve the existing production signing-certificate identity mismatch and verify update compatibility.
6. Do not publish until the physical-device Radar, SIM/Cell ID, and RF tests pass.
