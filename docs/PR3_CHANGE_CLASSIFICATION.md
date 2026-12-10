# PR #3 Change Classification

## Classification Categories
- **A — PRESERVE:** Useful, compatible functionality retained as-is.
- **B — REIMPLEMENT:** Useful functionality adapted to the current `com.aistudio.sentinelshield.prosec` architecture.
- **C — REPLACE:** Obsolete or insecure implementation replaced with a secure counterpart.
- **D — REJECT:** Redundant, broken, or incompatible implementation.
- **E — MANUAL REVIEW:** Requires architectural clarification or owner approval.

## File-by-File Classification Table

| File Path / Component | Original SHA | Classification | Proposed Action & Rationale |
|-----------------------|--------------|----------------|-----------------------------|
| `app/src/main/java/com/example/MainActivity.kt` | `b7e411c` | **D — REJECT** | Obsolete `com.example` namespace implementation replaced by canonical `com.aistudio.sentinelshield.prosec.MainActivity`. |
| `app/src/main/java/com/example/viewmodel/SentinelViewModel.kt` | `b7e411c` | **D — REJECT** | Superseded by canonical `com.aistudio.sentinelshield.prosec.viewmodel.SentinelViewModel`. |
| `app/src/main/java/com/aistudio/sentinelshield/prosec/ai/AppCheckInitializer.kt` | `b7e411c` | **A — PRESERVE** | Graceful Firebase App Check initialization with nullability guard for unconfigured builds. |
| `app/src/main/java/com/aistudio/sentinelshield/prosec/ai/GeminiApiService.kt` | `b7e411c` | **A — PRESERVE** | Gemini AI integration with error boundary mapping for missing Firebase configuration. |
| `app/src/main/java/com/aistudio/sentinelshield/prosec/telemetry/LocationCollector.kt` | `b7e411c` | **B — REIMPLEMENT** | Enhanced with immediate `fusedClient.lastLocation` query and mock location provider detection (`isLocationMocked`). |
| `app/src/main/java/com/aistudio/sentinelshield/prosec/ui/screens/GnssMonitorScreen.kt` | `b7e411c` | **A — PRESERVE** | GNSS monitor with runtime permission request card and telemetry provenance display. |
| `app/src/main/java/com/aistudio/sentinelshield/prosec/repositories/VpnRepository.kt` | `b7e411c` | **A — PRESERVE** | Local DNS blocker with selective category toggling (Spyware C2, Malware, Trackers) and query logging. |
| `app/src/main/manifest/AndroidManifest.xml` | `b7e411c` | **A — PRESERVE** | Permission-minimal manifest preserving SIM permission hardening (no `READ_PHONE_NUMBERS`). |
