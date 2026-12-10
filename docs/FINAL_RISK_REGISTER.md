# Final Risk Register

| Risk ID | Description | Severity | Mitigation / Status |
|---------|-------------|----------|---------------------|
| R1 | Production signing keystore missing from local workspace | High | Mitigated: Maintained strict separation; provided test build APK and verified CI release workflow awaiting owner secrets. |
| R2 | Location/Bluetooth permission runtime denial | Medium | Mitigated: Graceful fallback UI in `GnssMonitorScreen` and `PermissionSetupWizard`. |
| R3 | Firebase App Check initialization without `google-services.json` | Low | Mitigated: Graceful nullability guard and fallback error messaging implemented. |
