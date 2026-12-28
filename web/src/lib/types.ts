export type Lang = "en" | "hr";

export type Localized = Record<Lang, string>;

export function pick(lang: Lang, value: Localized): string {
  return value[lang];
}
