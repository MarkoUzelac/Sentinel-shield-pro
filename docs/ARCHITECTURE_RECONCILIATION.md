# Architecture Reconciliation: Sentinel Shield PRO

## Package Consolidation
- **Legacy Namespace:** `com.example` (Rejected in favor of canonical package structure).
- **Canonical Namespace:** `com.aistudio.sentinelshield.prosec` (Adopted across all source files, unit tests, and manifest declarations).

## Architectural Components
1. **MVVM Architecture:** Separation of concerns using Jetpack ViewModel (`SentinelViewModel`), repositories (`VpnRepository`, `CellRepository`, `SecurityRepository`), and Jetpack Compose UI screens.
2. **Local DNS Blocker:** VpnService implementation running locally on-device without external traffic tunneling, supporting categorical IOC filtering (Spyware C2, Malware, Trackers).
3. **Data Persistence:** Room database for local caching of cell towers, security findings, and DNS query history.
4. **Security & Telemetry:** Fused location and GNSS telemetry with explicit runtime permission flows and mock provider detection.
