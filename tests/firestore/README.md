# SentinelShield Firestore contract and emulator tests

This suite is isolated from production. It uses the Firestore Emulator and a demo project ID; it does not connect to the Spark production project or consume production data.

## Exact named database

- Database ID: ai-studio-android-sentinel-4c969cfa-c14e-49eb-80ee-c1317b231b24
- Rules source: repository-root firestore.rules
- Emulator port: 127.0.0.1:8085
- Demo project: demo-sentinelshield

The root firebase.json already declares the named database and emulator port. The emulator creates the named database from that configuration. Tests also request the exact database ID through RulesTestContext.firestore(DATABASE_ID).

## Run locally

Requirements: Node.js 20+, Java 21+ for current Firestore Emulator releases, and npm.

    cd tests/firestore
    npm install
    npm run typecheck
    npm run test:contract
    npm run test:rules

Or run both suites:

    npm test

The rules command invokes firebase emulators:exec; the emulator is shut down after the tests finish. The demo project ID prevents accidental access to live Firebase resources.

## Coverage

- TypeScript client contract: profile lengths/UID/integer, preference booleans/severity/ranges, finding enums/lengths/timestamp.
- Firestore Emulator: actual repository rules, owner-only access, unauthenticated access, UID spoofing, exact enums, lengths, numeric bounds, timestamps, unknown keys, and named database selection.
- Kotlin/JUnit: matching local boundary checks for the same requested profile, preference and finding fields.
- CI: runs the Kotlin unit test task and TypeScript + Firestore Emulator suites.

## Schema drift found on 2026-12-15

The current repository Security Rules are stricter/different from the simplified schema described in the implementation request:

1. Profile: lastSyncAtMs is optional in current rules, though the requested schema says it is required.
2. Preferences: current rules require userId, notifEnabledCategories, quiet-hour fields, signal threshold, audio toggles and openCellIdConsent in addition to the requested fields.
3. Security findings: current rules require userId, category, severity, classification, technicalEvidence, recommendedAction and confidence in addition to the requested fields.

The emulator suite includes explicit PREPROD PARITY GATE tests for all three requested schemas. They assert the target payloads are accepted by Security Rules; they are expected to fail against the current rules until the schema migration is completed. This keeps the CI gate red rather than allowing a green run while Android/Web client contracts and deployed rules disagree. Separate legacy-behavior tests document which current payloads still pass.

Do not deploy simplified rules or remove legacy fields until existing Firestore documents and every Android/Web writer have been migrated. A separate schema migration decision is required.

## Web panel integration status

The Web panel is maintained separately in MarkoUzelac/SentinelShield. A matching client validator and Node test suite have been added there on branch test/firestore-client-contract-2026-12-15, PR https://github.com/MarkoUzelac/SentinelShield/pull/2.

This repository keeps a TypeScript mirror inside the emulator harness so the cross-platform boundary suite can run with the rules. Keep the two TypeScript contract implementations synchronized until the projects adopt a shared versioned package. The Web PR is still open and unmerged; the client module is not yet part of the Web panel's production main branch.

## Production deployment gate

These tests validate local emulator behavior only. They do not deploy rules, verify the live database, or prove production billing/permissions. Before deployment:

1. Resolve and implement the schema migration; the parity-gate tests must pass.
2. Run Android unit tests.
3. Run Web typecheck/build in the actual Web panel repository.
4. Run this emulator suite.
5. Review the exact rules diff.
6. Deploy only the approved rules to the exact named database.
7. Perform a post-deploy smoke test with a dedicated test account.
