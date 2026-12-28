import type { Lang } from "../lib/types";
import { t } from "./copy";

export function deliveryLabel(lang: Lang, value: string): string {
  if (value === "One-Click") return t(lang, "oneClick");
  if (value === "Zero-Click") return t(lang, "zeroClick");
  if (value === "Network Injection") return t(lang, "networkInjection");
  return value;
}

export function platformLabel(lang: Lang, value: string): string {
  if (value === "Cross-platform") return t(lang, "crossPlatform");
  return value;
}

export function statusLabel(lang: Lang, value: string): string {
  if (value === "LIVE") return t(lang, "statusLive");
  if (value === "STAGING") return t(lang, "statusStaging");
  if (value === "PROTOTYPE") return t(lang, "statusPrototype");
  if (value === "PREVIEW") return t(lang, "statusPreview");
  if (value === "DEMO") return t(lang, "statusDemo");
  return value;
}
