# Sentinel Shield PRO — v1.0.6 candidate

**Source version:** `1.0.6` (`10006`). No production build is published here.

- Standard and round adaptive launcher icons show a high-contrast radar in dark mode and a centered shield in light mode. Android 13+ themed icons use the radar mask. Launchers may cache icons or override system themes.
- Local and CI builds share the same default version. A tag from an older commit no longer overrides it.
- Default builds use empty OpenCellID placeholders. Previously distributed credentials must be rotated by their owner.
- The download pages now match the checksum, size and debug signer of the existing 1.0.5 APK.

## Available download — v1.0.5

**Publisher:** UZY LABS  
**Package:** `com.uzylabs.sentinelshield.prosec`  
**Version name:** `1.0.5`  
**Version code:** `10005`  
**Status:** Debug test build. Production publication remains blocked until signing, CI, and physical-device checks pass.

## What changed in 1.0.5

- Applied the Sentinel Shield PRO icon pack to the launcher icon, adaptive foreground, monochrome icon, and notification glyph.
- Bottom navigation uses the pack feature icons for Dashboard, Radar, Map, Intel, and Command.
- MCC `901` is no longer classified as a reserved test network. ITU shared international assignments use that code, so treating it as an IMSI-catcher critical finding was a false alarm.
- Cellular test-MCC findings now describe a heuristic indicator rather than confirmed surveillance.
- Version name and version code advance from `1.0.4` / `10004` to `1.0.5` / `10005`.

## Installable artifact

The repository download page offers the debug APK built from this version:

- [Download guide](docs/DOWNLOAD.md)
- [Download page](docs/download.html)

A debug APK is not a production update. Production signing still requires the existing owner keystore, a reconciled certificate fingerprint, and device install testing.

## Previous 1.0.4 candidate notes

The 1.0.4 candidate documented forensic CSV/JSON export, the signal chart, the Cell Watch Quick Settings tile, and the Phosphor UI pass. Those items remain part of the 1.0.5 source. Their presence in source is not, by itself, a production verification result.
