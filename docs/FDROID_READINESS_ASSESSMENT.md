# F-Droid Readiness Assessment

- **License:** MIT License (Compatible with F-Droid).
- **Source Availability:** 100% open-source Kotlin/Compose code.
- **Build Reproducibility:** Gradle-based build with pinned dependencies in `libs.versions.toml`.
- **Proprietary Dependencies:** Optional Firebase AI Logic relies on Google Play services / Firebase SDKs, which can be cleanly bypassed via the built-in fallback when `google-services.json` is absent.
- **Status:** Potential candidate for F-Droid inclusion once official stable tag is published and signed.
