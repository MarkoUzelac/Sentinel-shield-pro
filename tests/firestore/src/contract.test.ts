import { describe, expect, it } from "vitest";
import {
  ContractValidationError,
  validateFinding,
  validatePreferences,
  validateProfile
} from "./contract.js";

const validProfile = {
  userId: "uid-1",
  displayName: "Sentinel",
  email: "user@example.test",
  lastSyncAtMs: 0
};

const validPreferences = {
  dnsSpywareC2Enabled: true,
  dnsMalwareEnabled: true,
  dnsTrackersEnabled: false,
  dnsIncludeUnverified: false,
  notifMinSeverity: "MEDIUM" as const,
  telemetryRefreshSeconds: 30,
  audioVolumeLevel: 0.5
};

const validFinding = {
  findingKind: "ANOMALY" as const,
  title: "Finding",
  description: "Evidence",
  observedAt: "2026-12-15T00:00:00Z",
  timestampMs: 0
};

describe("TypeScript client contract", () => {
  it("accepts profile inclusive boundaries", () => {
    expect(() => validateProfile({
      ...validProfile,
      displayName: "😀".repeat(80),
      email: "e".repeat(160)
    }, "uid-1")).not.toThrow();
  });

  it("rejects profile overlength, UID mismatch and negative integer", () => {
    expect(() => validateProfile({ ...validProfile, displayName: "x".repeat(81) }, "uid-1")).toThrow(ContractValidationError);
    expect(() => validateProfile(validProfile, "other-uid")).toThrow(ContractValidationError);
    expect(() => validateProfile({ ...validProfile, lastSyncAtMs: -1 }, "uid-1")).toThrow(ContractValidationError);
  });

  it("accepts severity and numeric endpoints", () => {
    expect(() => validatePreferences({ ...validPreferences, notifMinSeverity: "CRITICAL", telemetryRefreshSeconds: 3600, audioVolumeLevel: 1 })).not.toThrow();
    expect(() => validatePreferences({ ...validPreferences, notifMinSeverity: "INFO", telemetryRefreshSeconds: 0, audioVolumeLevel: 0 })).not.toThrow();
  });

  it("rejects invalid severity, refresh and volume", () => {
    expect(() => validatePreferences({ ...validPreferences, notifMinSeverity: "URGENT" as never })).toThrow(ContractValidationError);
    expect(() => validatePreferences({ ...validPreferences, telemetryRefreshSeconds: 3601 })).toThrow(ContractValidationError);
    expect(() => validatePreferences({ ...validPreferences, audioVolumeLevel: Number.NaN })).toThrow(ContractValidationError);
    expect(() => validatePreferences({ ...validPreferences, audioVolumeLevel: 1.01 })).toThrow(ContractValidationError);
  });

  it("accepts finding inclusive boundaries", () => {
    expect(() => validateFinding({
      ...validFinding,
      title: "t".repeat(200),
      description: "d".repeat(1000),
      observedAt: "o".repeat(64),
      timestampMs: Number.MAX_SAFE_INTEGER
    })).not.toThrow();
  });

  it("rejects invalid finding kind, lengths and negative timestamp", () => {
    expect(() => validateFinding({ ...validFinding, findingKind: "EVENT" as never })).toThrow(ContractValidationError);
    expect(() => validateFinding({ ...validFinding, title: "t".repeat(201) })).toThrow(ContractValidationError);
    expect(() => validateFinding({ ...validFinding, description: "d".repeat(1001) })).toThrow(ContractValidationError);
    expect(() => validateFinding({ ...validFinding, observedAt: "o".repeat(65) })).toThrow(ContractValidationError);
    expect(() => validateFinding({ ...validFinding, timestampMs: -1 })).toThrow(ContractValidationError);
  });
});
