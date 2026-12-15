# Repository structure and maintenance policy

## Canonical structure

- `.github/workflows/`: GitHub Actions automation.
- `app/src/main/`: Android app source, manifest and resources.
- `app/src/test/`: JVM/Robolectric tests.
- `app/src/androidTest/`: device/emulator instrumentation tests.
- `docs/`: maintained architecture, security and release documentation.
- `gradle/wrapper/`: pinned Gradle Wrapper.
- `scripts/`: deterministic helper scripts; never store secrets.
- `release/`: historical, verified release evidence only; not a new build output directory.

## Branch model

- `main`: protected integration branch.
- `feat/<topic>`, `fix/<topic>`, `docs/<topic>`, `chore/<topic>`: short-lived work.
- `release/<version>`: temporary release stabilization only while preparing a release.
- `backup/<topic>-<date>`: temporary recovery snapshots with documented provenance.

Do not create long-lived parallel branches for the same issue. Merge via pull request after required checks pass. Delete only merged short-lived branches after verifying their merge commit and preserving required evidence. Never mass-delete backups.

## Release integrity

Never place debug binaries in public production downloads. Signed APK/AAB publication requires successful CI, verified package/version metadata, alignment, signatures, checksum and the approved production signer fingerprint.
