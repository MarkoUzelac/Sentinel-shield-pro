const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function validProfilePayload(uid, created = pastDate(10000), updated = pastDate(1000)) {
  return {
    userId: uid,
    displayName: "Sentinel Operator",
    email: "operator@example.com",
    lastSyncAtMs: Date.now(),
    createdAt: created,
    updatedAt: updated,
  };
}

function validPrefsPayload(uid, created = pastDate(10000), updated = pastDate(1000)) {
  return {
    userId: uid,
    dnsSpywareC2Enabled: true,
    dnsMalwareEnabled: true,
    dnsTrackersEnabled: true,
    dnsIncludeUnverified: false,
    notifEnabledCategories: ["CRITICAL_SECURITY", "CELLULAR_CHANGES"],
    notifMinSeverity: "LOW",
    notifQuietHoursActive: false,
    notifQuietStartHour: 22,
    notifQuietEndHour: 7,
    notifSignalThresholdDbm: -105,
    audioMasterEnabled: false,
    audioDetectionEnabled: true,
    audioVibrationEnabled: true,
    audioVolumeLevel: 0.85,
    telemetryRefreshSeconds: 5,
    openCellIdConsent: false,
    createdAt: created,
    updatedAt: updated,
  };
}

function validEvidencePayload(uid, created = pastDate(10000), updated = pastDate(1000)) {
  return {
    userId: uid,
    localRecordId: 42,
    domain: "SECURITY",
    timestampMs: Date.now() - 2000,
    capturedAt: "2026-12-14T12:00:00Z",
    source: "CellAnomalyDetector",
    measurement: "TAC_MUTATION_SAME_CELL",
    confidence: "HIGH",
    verificationStatus: "VERIFIED",
    details: "MCC=310 MNC=410 CID=1024 TAC 100->999",
    createdAt: created,
    updatedAt: updated,
  };
}

function validFindingPayload(uid, created = pastDate(10000), updated = pastDate(1000)) {
  return {
    userId: uid,
    findingKind: "ANOMALY",
    category: "CELLULAR",
    severity: "HIGH",
    classification: "SUSPICIOUS",
    title: "TAC Mutation on Identical Cell ID",
    description: "Serving tower TAC changed while Cell ID remained static.",
    technicalEvidence: "CID=1024 TAC=100 -> TAC=999",
    recommendedAction: "Switch to airplane mode briefly and verify serving band.",
    confidence: "HIGH",
    observedAt: "2026-12-14T12:00:00Z",
    timestampMs: Date.now() - 2000,
    createdAt: created,
    updatedAt: updated,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("evidence_logs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("security_findings").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("app").get());
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created, created))
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastSyncAtMs: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Reject mutating createdAt or injecting ghost field or spoofing userId
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validProfilePayload(ALICE_UID, created, created),
      isAdmin: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, futureDate(), created))
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijack", updatedAt: pastDate(200) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
});

test("App preferences sync rules enforce strict validation and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const alicePrefRef = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("app");
  await assertSucceeds(alicePrefRef.set(validPrefsPayload(ALICE_UID, created, created)));

  await assertSucceeds(
    alicePrefRef.update({
      dnsTrackersEnabled: false,
      telemetryRefreshSeconds: 10,
      updatedAt: pastDate(300),
    })
  );

  // Invalid enum or out-of-range refresh rejected
  await assertFails(
    alicePrefRef.update({
      notifMinSeverity: "UNKNOWN",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    alicePrefRef.update({
      telemetryRefreshSeconds: 99999,
      updatedAt: pastDate(200),
    })
  );
  // Cross-user rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("app").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").get());
});

test("Evidence logs create, update, list, delete, and anti-id-field parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Empty collection list succeeds for owner (does not reference existing().userId)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("evidence_logs").get());

  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("evidence_logs").doc("ev_42");
  await assertSucceeds(logRef.set(validEvidencePayload(ALICE_UID, created, created)));

  // Reject including `@DocumentId` `"id"` inside document data
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("evidence_logs").doc("ev_43").set({
      id: "ev_43",
      ...validEvidencePayload(ALICE_UID, created, created),
    })
  );

  // Update mutable fields only
  await assertSucceeds(
    logRef.update({
      verificationStatus: "CONFIRMED",
      updatedAt: pastDate(200),
    })
  );

  // List and delete by owner succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("evidence_logs").orderBy("timestampMs", "desc").limit(100).get()
  );
  await assertSucceeds(logRef.delete());

  // Cross-user rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("evidence_logs").get());
});

test("Security findings create, update, enum enforcement, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const findingRef = aliceDb.collection("users").doc(ALICE_UID).collection("security_findings").doc("finding_1");
  await assertSucceeds(findingRef.set(validFindingPayload(ALICE_UID, created, created)));

  // Reject invalid findingKind
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("security_findings").doc("finding_2").set({
      ...validFindingPayload(ALICE_UID, created, created),
      findingKind: "FAKE",
    })
  );

  // Owner query succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("security_findings").orderBy("timestampMs", "desc").limit(100).get()
  );

  // Cross-user rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("security_findings").doc("finding_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("security_findings").doc("finding_1").delete());
});
