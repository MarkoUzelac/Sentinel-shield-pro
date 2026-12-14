import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  type RulesTestEnvironment
} from "@firebase/rules-unit-testing";
import { doc, serverTimestamp, setDoc } from "firebase/firestore";
import { afterAll, beforeAll, describe, it } from "vitest";

const DATABASE_ID =
  "ai-studio-android-sentinel-4c969cfa-c14e-49eb-80ee-c1317b231b24";
const PROJECT_ID = "demo-sentinelshield";
let env: RulesTestEnvironment;

beforeAll(async () => {
  // Root firebase.json binds this named database to firestore.rules.
  // This suite targets the named DB, never (default).
  env = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { host: "127.0.0.1", port: 8085 }
  });
});

afterAll(async () => {
  await env.cleanup();
});

function profile(uid: string, displayName = "Sentinel Operator") {
  return {
    userId: uid,
    displayName,
    lastSyncAtMs: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
}

function currentPreferences(uid: string) {
  return {
    userId: uid,
    dnsSpywareC2Enabled: true,
    dnsMalwareEnabled: true,
    dnsTrackersEnabled: true,
    dnsIncludeUnverified: false,
    notifEnabledCategories: [],
    notifMinSeverity: "CRITICAL",
    notifQuietHoursActive: false,
    notifQuietStartHour: 22,
    notifQuietEndHour: 7,
    notifSignalThresholdDbm: -105,
    audioMasterEnabled: false,
    audioDetectionEnabled: true,
    audioVibrationEnabled: true,
    audioVolumeLevel: 1.0,
    telemetryRefreshSeconds: 3600,
    openCellIdConsent: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
}

function currentFinding(uid: string) {
  return {
    userId: uid,
    findingKind: "ANOMALY",
    category: "CELLULAR",
    severity: "HIGH",
    classification: "SIGNAL",
    title: "Finding",
    description: "Evidence",
    technicalEvidence: "",
    recommendedAction: "",
    confidence: "MEDIUM",
    observedAt: "2026-12-15T00:00:00Z",
    timestampMs: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
}

describe("Firestore Security Rules — named database", () => {
  it("allows an owner to create a valid profile", async () => {
    const db = env.authenticatedContext("owner-profile").firestore(DATABASE_ID);
    await assertSucceeds(setDoc(doc(db, "users/owner-profile"), profile("owner-profile")));
  });

  it("rejects profile UID spoofing and overlength display names", async () => {
    const db = env.authenticatedContext("owner-profile-invalid").firestore(DATABASE_ID);
    await assertFails(setDoc(doc(db, "users/owner-profile-invalid"), profile("someone-else")));
    const longNameDb = env.authenticatedContext("owner-profile-invalid-2").firestore(DATABASE_ID);
    await assertFails(setDoc(
      doc(longNameDb, "users/owner-profile-invalid-2"),
      profile("owner-profile-invalid-2", "x".repeat(81))
    ));
  });

  it("documents current profile rule drift: lastSyncAtMs is optional in rules", async () => {
    const db = env.authenticatedContext("profile-optional-sync").firestore(DATABASE_ID);
    const payload = {
      userId: "profile-optional-sync",
      displayName: "Valid Name",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    await assertSucceeds(setDoc(doc(db, "users/profile-optional-sync"), payload));
  });

  it("allows the complete current preferences schema", async () => {
    const db = env.authenticatedContext("prefs-owner").firestore(DATABASE_ID);
    await assertSucceeds(setDoc(
      doc(db, "users/prefs-owner/preferences/app"),
      currentPreferences("prefs-owner")
    ));
  });

  it("rejects the simplified preferences payload from the requested schema", async () => {
    const db = env.authenticatedContext("prefs-minimal").firestore(DATABASE_ID);
    const simplified = {
      dnsSpywareC2Enabled: true,
      dnsMalwareEnabled: true,
      dnsTrackersEnabled: true,
      dnsIncludeUnverified: false,
      notifMinSeverity: "HIGH",
      telemetryRefreshSeconds: 60,
      audioVolumeLevel: 0.5,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    await assertFails(setDoc(doc(db, "users/prefs-minimal/preferences/app"), simplified));
  });

  it("rejects invalid preference enum and numeric boundaries", async () => {
    const db = env.authenticatedContext("prefs-invalid").firestore(DATABASE_ID);
    await assertFails(setDoc(
      doc(db, "users/prefs-invalid/preferences/app"),
      { ...currentPreferences("prefs-invalid"), notifMinSeverity: "URGENT" }
    ));
    await assertFails(setDoc(
      doc(db, "users/prefs-invalid-2/preferences/app"),
      { ...currentPreferences("prefs-invalid-2"), telemetryRefreshSeconds: 3601 }
    ));
    await assertFails(setDoc(
      doc(db, "users/prefs-invalid-3/preferences/app"),
      { ...currentPreferences("prefs-invalid-3"), audioVolumeLevel: 1.01 }
    ));
  });

  it("allows a complete current security finding", async () => {
    const db = env.authenticatedContext("finding-owner").firestore(DATABASE_ID);
    await assertSucceeds(setDoc(
      doc(db, "users/finding-owner/security_findings/finding-1"),
      currentFinding("finding-owner")
    ));
  });

  it("rejects the simplified finding payload from the requested schema", async () => {
    const db = env.authenticatedContext("finding-minimal").firestore(DATABASE_ID);
    const simplified = {
      findingKind: "SECURITY_EVENT",
      title: "Finding",
      description: "Evidence",
      observedAt: "2026-12-15T00:00:00Z",
      timestampMs: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    await assertFails(setDoc(
      doc(db, "users/finding-minimal/security_findings/finding-1"),
      simplified
    ));
  });

  it("rejects invalid finding enum, title length and negative timestamp", async () => {
    const db = env.authenticatedContext("finding-invalid").firestore(DATABASE_ID);
    await assertFails(setDoc(
      doc(db, "users/finding-invalid/security_findings/finding-1"),
      { ...currentFinding("finding-invalid"), findingKind: "EVENT" }
    ));
    await assertFails(setDoc(
      doc(db, "users/finding-invalid-2/security_findings/finding-1"),
      { ...currentFinding("finding-invalid-2"), title: "x".repeat(201) }
    ));
    await assertFails(setDoc(
      doc(db, "users/finding-invalid-3/security_findings/finding-1"),
      { ...currentFinding("finding-invalid-3"), timestampMs: -1 }
    ));
  });

  it("denies unauthenticated and cross-user writes", async () => {
    const anonymousDb = env.unauthenticatedContext().firestore(DATABASE_ID);
    await assertFails(setDoc(doc(anonymousDb, "users/anonymous"), profile("anonymous")));

    const attackerDb = env.authenticatedContext("attacker").firestore(DATABASE_ID);
    await assertFails(setDoc(doc(attackerDb, "users/victim"), profile("victim")));
  });

  it("rejects unknown fields due to hasOnly schema guards", async () => {
    const db = env.authenticatedContext("extra-field").firestore(DATABASE_ID);
    await assertFails(setDoc(
      doc(db, "users/extra-field"),
      { ...profile("extra-field"), admin: true }
    ));
  });

  // These are deliberate pre-production parity gates. They must pass only after
  // firestore.rules has been migrated to the requested client schema.
  it("PREPROD PARITY GATE: requires lastSyncAtMs on profile creation", async () => {
    const db = env.authenticatedContext("profile-parity").firestore(DATABASE_ID);
    await assertFails(setDoc(doc(db, "users/profile-parity"), {
      userId: "profile-parity",
      displayName: "Valid Name",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    }));
  });

  it("PREPROD PARITY GATE: accepts the requested minimal preferences schema", async () => {
    const db = env.authenticatedContext("prefs-parity").firestore(DATABASE_ID);
    await assertSucceeds(setDoc(doc(db, "users/prefs-parity/preferences/app"), {
      dnsSpywareC2Enabled: true,
      dnsMalwareEnabled: true,
      dnsTrackersEnabled: false,
      dnsIncludeUnverified: false,
      notifMinSeverity: "HIGH",
      telemetryRefreshSeconds: 3600,
      audioVolumeLevel: 1.0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    }));
  });

  it("PREPROD PARITY GATE: accepts the requested minimal finding schema", async () => {
    const db = env.authenticatedContext("finding-parity").firestore(DATABASE_ID);
    await assertSucceeds(setDoc(doc(db, "users/finding-parity/security_findings/finding-1"), {
      findingKind: "SECURITY_EVENT",
      title: "Valid finding",
      description: "Evidence",
      observedAt: "2026-12-15T00:00:00Z",
      timestampMs: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    }));
  });
});
