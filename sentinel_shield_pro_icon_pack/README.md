# Sentinel Shield Pro — Icon Pack

A portfolio-aligned icon and brand asset pack for the Sentinel Shield Pro Android app, website, GitHub and documentation.

## Visual identity
- Graphite/OLED black `#080C0A`; surfaces `#101713` and `#17221B`
- Warm white `#E8F2EC`; phosphor green `#65FF9A`; secondary green `#A6EFC0`
- Restrained teal/cyan `#00D7C8` and `#36DCE8`
- Typography: IBM Plex Sans / IBM Plex Mono

## Contents
- `brand/` — shield emblem, wordmark, design tokens, transparent PNG exports
- `android/launcher/` — launcher SVG and PNG sizes
- `android/adaptive/` — transparent adaptive foreground SVG/PNG
- `android/notification/` — monochrome notification SVG/PNG
- `feature-icons/` — 20 security-module SVG and PNG icons
- `ui-icons/` — 20 UI SVG and PNG glyphs
- `favicon/` — SVG, PNG sizes and ICO
- `reference/` — generated visual direction reference
- `docs/GOOGLE_AI_STUDIO_PROMPT.md` — copy/paste UI implementation prompt

## Android integration
Use `android/launcher/sentinel-launcher-512.png` as the high-resolution launcher source. Use `android/adaptive/sentinel-adaptive-foreground.svg` as a vector source for adaptive foreground (convert to VectorDrawable XML if required by the build). Set the adaptive background separately to `#080C0A`. The notification glyph is white on transparent. Verify launcher masking and safe zones on a real Android device.

## Transparency and production notes
SVG assets have transparent backgrounds except launcher artwork, which intentionally has a rounded-square dark tile. Transparent logo PNGs and feature/UI PNGs contain alpha transparency. PNGs are optimized and intended to remain below 1 MB each.

The reference image is an illustrative design board, not a real application screenshot or proof that the displayed security features are implemented.

## Google AI Studio
Upload/extract the pack and paste `docs/GOOGLE_AI_STUDIO_PROMPT.md` into Google AI Studio. Ask it to use the supplied assets as source files and implement the existing app UI without fabricating security functionality.
