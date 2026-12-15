# SENTINEL SHIELD PRO — GOOGLE AI STUDIO VISUAL IMPLEMENTATION BRIEF

Use this icon pack as the authoritative brand asset library. Use the reference image for visual direction only; do not reproduce the board as a flat screenshot.

## Brand identity
- Product: Sentinel Shield Pro, Android cybersecurity and privacy application.
- Background: #080C0A; surfaces: #101713 and #17221B.
- Primary text: #E8F2EC; secondary text: #A6EFC0.
- Primary accent: #65FF9A (phosphor green). Secondary accent: #00D7C8. Technical cyan: #36DCE8, used sparingly.
- Typography: IBM Plex Sans; IBM Plex Mono for telemetry and technical values.
- Mood: premium developer/security portfolio, clean, precise, restrained, enterprise-grade. Avoid excessive Matrix effects, gaming styling, ornamental glows and clutter.

## Asset mapping
Use SVGs from brand/, app-icons/, feature-icons/svg/ and ui-icons/svg/. Use android/launcher/ for launcher raster exports, android/adaptive/ for transparent adaptive foreground, android/notification/ for the monochrome notification glyph, and favicon/ for website favicons. Do not bake text into small icons. Keep icons crisp at 16, 24 and 48 px.

## Build real responsive interfaces, not mockups
Implement Home/Security Dashboard, Threat Scan, Network Guard, Privacy Shield, RF Band Scan, SIM Guard, VPN Secure, Bluetooth inspection, Location Privacy, Signal Monitor, Device Health/App Integrity, Notifications/Scan History, Settings/Diagnostics/About.

## Dashboard behavior
Show protection status, last scan time, module statuses and actions. Statuses must reflect actual app state. Never invent successful scans, malware detections, VPN connectivity or protection coverage. Include loading, empty, offline, permission-required, unsupported-hardware, failure and retry states.

## Engineering constraints
Preserve the existing application architecture and package identity. Do not remove working functionality to simplify UI. Separate UI from security logic. Use accessible labels, touch targets of at least 44 dp, adequate contrast and reduced-motion support. Preserve Android permission and foreground-service requirements. Never expose API keys, signing secrets or personal data. Do not claim a feature is operational unless the existing implementation proves it.

## Deliverables
Generate reusable UI components, screen layouts, navigation, design tokens and an asset-to-component map. Inspect the existing project before changing source code. Do not fabricate test results or claim a release build exists unless it has actually been built, signed, installed and verified.
