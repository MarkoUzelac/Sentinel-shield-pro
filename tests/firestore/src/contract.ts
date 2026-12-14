export const FIRESTORE_DATABASE_ID =
  "ai-studio-android-sentinel-4c969cfa-c14e-49eb-80ee-c1317b231b24";

export const NOTIFICATION_SEVERITIES = [
  "INFO", "LOW", "MEDIUM", "HIGH", "CRITICAL"
] as const;

export const FINDING_KINDS = ["ANOMALY", "SECURITY_EVENT"] as const;

export type NotificationSeverity = typeof NOTIFICATION_SEVERITIES[number];
export type FindingKind = typeof FINDING_KINDS[number];

export interface ProfileInput {
  userId: string;
  displayName: string;
  email?: string;
  lastSyncAtMs: number;
}

export interface PreferencesInput {
  dnsSpywareC2Enabled: boolean;
  dnsMalwareEnabled: boolean;
  dnsTrackersEnabled: boolean;
  dnsIncludeUnverified: boolean;
  notifMinSeverity: NotificationSeverity;
  telemetryRefreshSeconds: number;
  audioVolumeLevel: number;
}

export interface FindingInput {
  findingKind: FindingKind;
  title: string;
  description: string;
  observedAt: string;
  timestampMs: number;
}

export class ContractValidationError extends Error {
  constructor(readonly field: string, message: string) {
    super(field + ": " + message);
    this.name = "ContractValidationError";
  }
}

function codePointLength(value: string): number {
  return Array.from(value).length;
}

function stringField(field: string, value: unknown, min: number, max: number): asserts value is string {
  if (typeof value !== "string" || codePointLength(value) < min || codePointLength(value) > max) {
    throw new ContractValidationError(field, "must be " + min + ".." + max + " Unicode code points");
  }
}

function integerField(field: string, value: unknown, min: number, max: number): asserts value is number {
  if (typeof value !== "number" || !Number.isSafeInteger(value) || value < min || value > max) {
    throw new ContractValidationError(field, "must be an integer in " + min + ".." + max);
  }
}

export function validateProfile(input: ProfileInput, authenticatedUid: string): void {
  if (!authenticatedUid || input.userId !== authenticatedUid) {
    throw new ContractValidationError("userId", "must equal authenticated UID");
  }
  stringField("displayName", input.displayName, 1, 80);
  if (input.email !== undefined) stringField("email", input.email, 0, 160);
  integerField("lastSyncAtMs", input.lastSyncAtMs, 0, Number.MAX_SAFE_INTEGER);
}

export function validatePreferences(input: PreferencesInput): void {
  for (const key of [
    "dnsSpywareC2Enabled",
    "dnsMalwareEnabled",
    "dnsTrackersEnabled",
    "dnsIncludeUnverified"
  ] as const) {
    if (typeof input[key] !== "boolean") {
      throw new ContractValidationError(key, "must be boolean");
    }
  }
  if (!(NOTIFICATION_SEVERITIES as readonly string[]).includes(input.notifMinSeverity)) {
    throw new ContractValidationError("notifMinSeverity", "invalid severity");
  }
  integerField("telemetryRefreshSeconds", input.telemetryRefreshSeconds, 0, 3600);
  if (
    typeof input.audioVolumeLevel !== "number" ||
    !Number.isFinite(input.audioVolumeLevel) ||
    input.audioVolumeLevel < 0 ||
    input.audioVolumeLevel > 1
  ) {
    throw new ContractValidationError("audioVolumeLevel", "must be finite and 0.0..1.0");
  }
}

export function validateFinding(input: FindingInput): void {
  if (!(FINDING_KINDS as readonly string[]).includes(input.findingKind)) {
    throw new ContractValidationError("findingKind", "invalid finding kind");
  }
  stringField("title", input.title, 1, 200);
  stringField("description", input.description, 0, 1000);
  stringField("observedAt", input.observedAt, 1, 64);
  integerField("timestampMs", input.timestampMs, 0, Number.MAX_SAFE_INTEGER);
}
