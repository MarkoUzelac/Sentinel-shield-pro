# Mobile Security Threat Landscape & Defensive Research Reference

> **Sentinel Shield PRO — README Addendum**  
> Research snapshot reviewed: **26 November 2026**  
> Primary source reviewed: [SecHub Pro — Mobilna Sigurnost i Detekcija Praćenja](https://netsecviolations.netlify.app/) (saved browser snapshot supplied with this task).  
> This document extends the Sentinel Shield PRO product documentation. It does **not** certify that every external tool, data source, or detection method listed here is integrated into the application.

## 1. Purpose and scope

This appendix records the mobile-surveillance, cellular-network, spyware, OSINT, privacy, and regulatory topics relevant to Sentinel Shield PRO. It is intended to:

- explain the threat families that can affect mobile-device privacy;
- distinguish ordinary Android telemetry from specialist forensic or radio-monitoring capabilities;
- identify external defensive tools and research sources;
- document how the available evidence can be interpreted by Sentinel Shield PRO;
- prevent the application from presenting a heuristic anomaly as confirmed surveillance.

Sentinel Shield PRO is an **evidence-first Android diagnostic and security-awareness application**. It can observe selected information exposed by Android system APIs and classify patterns in that information. It is not a cellular-operator monitoring system, a baseband forensic laboratory, a universal malware scanner, or a guarantee that a device is free from surveillance.

## 2. Evidence and confidence model

Security findings must preserve the distinction between what the device reported and what an analyst infers from it.

| Evidence state | Meaning | Recommended wording |
|---|---|---|
| `VERIFIED` | The stated system condition is directly supported by the relevant source and was successfully checked. | “An open Wi-Fi network is currently reported by Android.” |
| `POTENTIAL_ANOMALY` | A measured pattern is unusual and merits investigation, but has plausible benign explanations. | “A cellular handover pattern requires review.” |
| `NO_DETECTED_ANOMALY` | No configured rule matched the observations available during this check. | “No configured anomaly was detected in the available telemetry.” |
| `INSUFFICIENT_EVIDENCE` | Available observations are incomplete or too sparse to support a meaningful conclusion. | “There is not enough telemetry to assess this condition.” |
| `UNAVAILABLE` | The operating system, hardware, permissions, SIM, or network did not provide the required data. | “Cellular identity data is unavailable; no conclusion can be drawn.” |

**A lack of an alert is not proof that a device is clean.** A positive heuristic is not proof of an attacker. Each finding should include the source API or dataset, collection timestamp, freshness, the raw values used by the rule, the rule version, and a confidence explanation.

The application should use wording such as **“possible rogue-cell indicator”** rather than **“IMSI catcher detected”**, unless a specialist method has independently verified the device or radio environment.

## 3. Threat landscape

The source page describes the following threat families. They are included here as research and education categories, not as claims that Sentinel Shield PRO can detect each family directly.

### 3.1 Commercial mobile spyware

Examples named in the source include **Pegasus** (NSO Group), **Predator** (Intellexa), **FinFisher / FinSpy**, **Candiru / DevilsTongue**, and **Hermit** (RCS Lab).

These products belong to the commercial spyware ecosystem. Depending on the product, campaign, exploit chain, and target device, compromise may involve malicious links, exploit delivery through messaging or browser components, deceptive applications, or other highly targeted delivery methods. Some campaigns have used zero-click exploitation, meaning that the target did not need to tap a conventional malicious link.

Potential impact can include access to communications, device data, location, microphone, camera, or other privileged functions. The capabilities and delivery methods vary by campaign; a generic description must not be treated as a reliable signature for every infection.

**Sentinel Shield PRO boundary:** Standard Android telephony, Wi-Fi, BLE, network, and device-posture telemetry cannot establish that Pegasus, Predator, or another advanced spyware implant is present. The application must not label a device “Pegasus infected” or “clean” based only on battery usage, signal changes, permission lists, or ordinary network observations.

**External forensic reference:** [Amnesty International Security Lab — Mobile Verification Toolkit (MVT)](https://github.com/mvt-project/mvt) and its [documentation](https://docs.mvt.re/en/stable/). MVT examines forensic artifacts and known indicators of compromise. It is a specialist forensic workflow, not a real-time Android antivirus scanner. Its Android methodology documents material limitations in the diagnostic data available from Android devices; see [MVT Android forensic methodology](https://docs.mvt.re/en/stable/android/methodology/).

### 3.2 Stalkerware and covert monitoring applications

The source names products such as **mSpy, FlexiSpy, Cocospy, Hoverwatch, and Cerberus** as examples of software that may be misused for covert monitoring. Stalkerware may abuse device access, accessibility privileges, device-administrator privileges, notification access, account credentials, or cloud-account access. The exact permissions and installation path vary by product and Android version.

Defensive review can include:

- unfamiliar applications and recently installed packages;
- device-admin applications and accessibility services;
- notification access, usage access, VPN profiles, and special app access;
- unusual battery, data, or background activity, interpreted cautiously;
- account sessions, recovery methods, and device-management profiles.

A suspicious permission or high background usage is an indicator to investigate, not proof of stalking. A person who suspects intimate-partner monitoring should consider personal safety before uninstalling software or changing account settings, because changes may alert the person conducting the monitoring.

**Sentinel Shield PRO boundary:** A device-posture check or application inventory is not equivalent to a validated stalkerware signature scanner. Do not describe the current app as a complete stalkerware-removal product unless a dedicated scanner, signature update process, and tested remediation workflow are added.

### 3.3 Cellular site simulators and rogue base stations

An **IMSI catcher**, also called a **cell-site simulator** or commonly associated with the commercial name **StingRay**, is equipment that imitates aspects of a cellular base station. Depending on its configuration and the network generation, such equipment may collect subscriber or device identifiers, induce suspicious registration behavior, or facilitate certain forms of interception or tracking.

Possible investigative indicators discussed in the source include unexpected legacy-network fallback, unusual cell-identity changes, unexpected area-code changes, abnormal handover patterns, and suspicious radio conditions. These indicators are not unique to rogue equipment. Network maintenance, roaming, congestion, mobility, terrain, indoor attenuation, modem behavior, and ordinary coverage transitions can create similar observations.

**Sentinel Shield PRO boundary:** The application can inspect cellular metadata exposed by Android, such as serving and neighboring cell observations, MCC/MNC, cell identity, TAC/LAC, radio technology, and signal metrics where the device and OS expose them. That is not the same as reading baseband signalling, identifying every rogue base station, or proving that a cell is malicious. A normal non-root Android app cannot cryptographically authenticate every cell tower or observe every radio-layer event.

Specialist references:

- [EFF Rayhunter](https://github.com/EFForg/rayhunter) — a cell-site-simulator detection project designed for specific mobile-hotspot hardware and compatible devices; it is not a generic Android app feature.
- [SnoopSnitch](https://play.google.com/store/apps/details?id=de.srlabs.snoopsnitch) — its active network monitoring and attack-analysis functions require a compatible rooted Qualcomm-based device; firmware patch analysis has different requirements.
- [AIMSICD project](https://github.com/CellularPrivacy/Android-IMSI-Catcher-Detector) — an open-source Android research project. Device compatibility, Android-version support, project activity, and false-positive behavior must be checked before recommending it to users.

### 3.4 SS7 and Diameter signalling abuse

SS7 and Diameter are telecommunications signalling systems used in mobile-network interconnection and roaming. Weaknesses or trusted-network abuse can create risks involving subscriber-location disclosure, call or message routing, and authentication flows. These issues are generally investigated at the operator, interconnect, or specialist telecom-security level.

**Sentinel Shield PRO boundary:** A consumer Android application cannot inspect the global SS7/Diameter signalling fabric or independently prove that an operator-side signalling attack has occurred. The app may document user-visible symptoms, but it must not claim SS7 attack detection without operator-side or specialist network evidence.

### 3.5 Government and large-scale network surveillance

The source refers to programmes and systems commonly discussed in public reporting, including **PRISM**, **XKeyscore**, and **Tempora**. These are useful as historical and policy context for understanding collection at service-provider, internet-backbone, or intelligence-agency levels.

**Sentinel Shield PRO boundary:** Such collection cannot be confirmed or ruled out by ordinary handset telemetry. The app should focus on user-controllable safeguards: secure device configuration, encrypted communication services, account security, careful application permissions, and transparent network diagnostics.

### 3.6 Biometric search and face-image scraping

The source names services such as **Clearview AI** and **PimEyes** in connection with the collection and search of face images. This is a privacy and biometric-data issue rather than a cellular-radio event.

The EU AI Act prohibits certain AI practices, including creating or expanding facial-recognition databases through untargeted scraping of facial images from the internet or CCTV footage. The precise legal scope and applicable exceptions must be read from the Regulation itself; this is not a blanket statement that every form of face search is prohibited.

**Sentinel Shield PRO boundary:** The current cellular and wireless telemetry modules do not detect whether a person's photograph has been scraped into a remote facial-recognition database. This topic belongs in educational privacy guidance and links to the relevant data-protection authority procedures.

### 3.7 Advertising technology and cross-site tracking

The source discusses **Meta Pixel**, **Google Analytics**, and **real-time bidding (RTB)** as examples of web-based tracking and advertising infrastructure. These systems can expose browsing or advertising identifiers to third parties, depending on implementation, consent, browser controls, and applicable law.

Defensive browser references include [uBlock Origin](https://ublockorigin.com/), [Privacy Badger](https://privacybadger.org/), and [EFF Cover Your Tracks](https://coveryourtracks.eff.org/).

**Sentinel Shield PRO boundary:** These browser tools are not Android cellular-threat detectors. Sentinel Shield PRO should not state that it blocks web trackers unless it has an implemented and tested browser-filtering, DNS-filtering, or VPN-based blocking feature with a documented blocklist and coverage scope.

### 3.8 Lawful interception systems

The source lists **OpenLI** as an ETSI-oriented lawful-interception framework for telecommunications environments. This is an operator/infrastructure topic, not an end-user security utility. Any interception capability is subject to strict statutory authority, oversight, and jurisdiction-specific rules.

**Sentinel Shield PRO boundary:** The app is defensive and diagnostic. It must not implement interception, covert collection of other people's identifiers, or unauthorised monitoring functionality.

## 4. External tools and datasets mentioned by the source

| Tool / source | Main purpose | Relevance to Sentinel Shield PRO | Important limitation |
|---|---|---|---|
| **MVT (Amnesty International)** | Forensic analysis of Android/iOS artifacts and known spyware indicators. | Reference workflow for specialist spyware investigations. | Not a real-time scanner; Android artifact coverage is limited and acquisition requires a suitable forensic process. |
| **AndroidQF** | Collection of Android forensic artifacts for later analysis. | Possible external forensic hand-off workflow. | Not currently represented as an in-app Sentinel Shield PRO capability. |
| **Rayhunter (EFF)** | Research and detection of cellular site simulators on supported hardware. | Specialist companion-tool reference. | Requires compatible hotspot/device hardware; not a standard Android application module. |
| **SnoopSnitch** | Firmware patch assessment and, on compatible devices, mobile-network security monitoring. | Reference for radio-security research. | Active monitoring requires a compatible rooted Qualcomm-based handset. |
| **AIMSICD** | Open-source Android research project focused on IMSI-catcher indicators. | Historical/technical reference. | Compatibility and maintenance status must be assessed; it does not provide secure calls, secure messaging, or full malware protection. |
| **OpenCellID** | Community-contributed cellular cell-position dataset. | External enrichment of observed cell identities on the map. | Positions are estimates, not guaranteed physical mast coordinates or the phone's live location. Requires the correct network and cell identifiers. |
| **ExifTool** | Reads and writes metadata in image, video, and document formats. | Useful for an optional local metadata-inspection workflow. | Not a spyware detector and not currently an in-app capability unless separately implemented. |
| **SpiderFoot / Maltego CE** | OSINT collection and relationship analysis. | External research references. | Results can be incomplete, stale, or misattributed; not proof of device compromise. |
| **Have I Been Pwned** | Checks email addresses and other supported identifiers against known breach data. | Optional account-exposure guidance. | A missing result does not prove an account was never compromised; not a phone-forensics service. |
| **IntelX** | Search and analysis of indexed public or exposed data sources. | Optional OSINT reference. | Coverage, lawful access, account requirements, and data reliability vary. Do not upload sensitive identifiers without user consent. |
| **OpenLI** | Lawful-interception framework for telecom/operator environments. | Context for operator-side capabilities and legal boundaries. | Not an end-user diagnostic tool and not an integration target for Sentinel Shield PRO. |
| **simple-IMSI-catcher.py / X3RX3SSec IMSI_Catcher** | Research examples involving cellular capture equipment. | Background context for understanding dual-use cellular research. | High legal and operational risk; not recommended, embedded, or operationalised in Sentinel Shield PRO. |

### 4.1 OpenCellID data must be labelled correctly

OpenCellID lookup results are estimated cell positions derived from contributed observations. They are not a surveyed location of the physical antenna, a guaranteed coverage radius, or the live GPS position of a subscriber. A lookup requires appropriate network identifiers, including MCC, MNC, area code, and cell ID; a cell ID alone is not globally unique enough for a reliable lookup.

When OpenCellID data is displayed or redistributed, follow its attribution and licence requirements. The current OpenCellID documentation states that its data is made available under **CC BY-SA 4.0** and requires attribution when shared.

## 5. Data-source architecture and provenance

The source page groups its information around the following source categories. These are **reference categories from SecHub Pro**, not a claim that all are connected to Sentinel Shield PRO.

1. **Device and network measurements:** Android system APIs, browser WebRTC/STUN checks, and public speed-test infrastructure such as Cloudflare's speed test.
2. **IP-based geolocation:** services such as IP-API can estimate a network's public-IP region. IP location is not GPS and may be affected by VPNs, carrier gateways, and shared addressing.
3. **Law and regulatory references:** EUR-Lex, Narodne novine, GDPR, NIS2, and national legislation.
4. **Mobile forensics and spyware indicators:** MVT, iVerify, and curated stalkerware/spyware indicator sources.
5. **Cellular security research:** SnoopSnitch, AIMSICD, and specialist cell-site-simulator research.
6. **OSINT and breach exposure:** Have I Been Pwned, IntelX, metadata tools, and public research datasets.

For every external enrichment used by Sentinel Shield PRO, the UI and exported report should show:

- the provider or dataset name and URL;
- whether the value was measured on-device, retrieved remotely, or estimated;
- the exact lookup keys used (with sensitive identifiers redacted where appropriate);
- retrieval time, dataset version, and freshness;
- confidence and known limitations;
- whether any user data left the device and why.

External lookups should be optional, minimise transmitted data, disclose the destination, and avoid uploading raw device logs or sensitive identifiers without explicit user action and a clear explanation.

## 6. Mapping the research to the current Sentinel Shield PRO codebase

This table maps the topics above to the repository files inspected for this addendum. It describes code-level coverage; it is **not** a runtime test report.

| Research topic | Existing code area inspected | Current documented/implemented scope | What must not be claimed |
|---|---|---|---|
| Cellular identity and radio state | `CellTelemetryService.kt`, cellular collectors/repositories, `CellAnomalyDetector.kt` | Reads Android-exposed cell observations and evaluates history for selected cellular patterns. | It does not read all baseband signalling or authenticate every cell site. |
| Legacy-network fallback | `ThreatEngine.kt`, `SecurityRepository.kt`, `CellAnomalyDetector.kt` | Flags GSM/legacy connections and observed transitions from LTE/NR to older radio technologies. | A 2G/3G connection alone is not evidence of an IMSI catcher. |
| MCC/MNC and TAC/LAC anomalies | `CellAnomalyDetector.kt`, `SecurityRepository.kt` | Checks selected reserved/test MCC values, area-code availability, and changes in the reported area code for a reported cell identity. | A single code value or TAC/LAC change is not proof of a rogue base station. |
| Handover and signal anomalies | `CellAnomalyDetector.kt` | Evaluates rapid cell changes and abrupt signal drops in stored observations. | Mobility, coverage, interference, and network configuration can create similar patterns. |
| Wi-Fi security | `ThreatEngine.kt`, `SecurityRepository.kt`, Wi-Fi collectors | Inspects reported Wi-Fi security and can flag open/WEP conditions. | An active VPN does not make an unsafe access point trustworthy or guarantee anonymity. |
| BLE proximity | `SecurityRepository.kt`, BLE collectors | Observes nearby BLE devices and signal information where Android permits. | A nearby BLE advertisement does not identify its owner or prove that it is a tracker. |
| VPN and network state | `ThreatEngine.kt`, `SecurityRepository.kt`, network/VPN repositories | Reports observed connectivity and VPN state. | “VPN active” does not mean the user is anonymous or protected from application-level tracking. |
| Pegasus / Predator / FinSpy / Hermit forensics | No dedicated MVT/AndroidQF integration identified in the inspected files. | Educational guidance and external forensic references only. | Do not claim that the current app scans for, detects, removes, or rules out these implants. |
| SS7 / Diameter | No operator-side signalling integration identified. | Educational explanation only. | Do not claim handset-level SS7/Diameter attack detection. |
| Face-search scraping / RTB | No dedicated biometric-database or ad-tech inspection module identified. | Educational privacy references only. | Do not claim to detect remote facial-image scraping or block all advertising trackers. |

### 6.1 Important wording and severity safeguard

The current release-hardening branch reclassifies reserved/test MCC and same-network TAC/LAC changes as elevated heuristic indicators, excludes MCC 901 from the test-only set, and records anomaly evidence as `HEURISTIC` / `UNVERIFIED`. Abrupt 2G fallback with a signal drop is a high-severity heuristic, not a confirmed attack. These rules remain subject to unit-test and physical-device validation; none of them independently confirms an IMSI catcher or rogue base station.

Before presenting such results to end users, severity labels and wording should be aligned with the evidence model in the main README. In particular:

- do **not** classify MCC `901` as a test MCC: ITU-T E.212 allocates `901` as a shared MCC for international mobile networks. Check the complete MCC/MNC assignment and network context rather than treating `901` alone as malicious;
- compare cell identity together with MCC, MNC, radio technology, subscription, and available frequency/physical-cell identifiers where supported;
- require repeated, time-consistent observations before elevating a single change;
- keep `confidence = HEURISTIC` or an equivalent non-verified value for RF anomaly rules;
- reserve `VERIFIED` for facts directly established by the source, not for inferred attacker identity;
- include normal explanations such as roaming, coverage loss, handover, network maintenance, and device/vendor reporting differences.

This is a documentation and product-safety recommendation based on code inspection; no application source files were modified as part of this addendum.

## 7. Legal and regulatory reference notes

The SecHub Pro page contains useful legal pointers, but some references require correction or tighter wording before they are repeated in Sentinel Shield PRO documentation.

### 7.1 Croatia

- **Croatian Criminal Code, Article 143 — Unauthorised audio recording and eavesdropping:** the cited provision addresses unauthorised audio recording of privately spoken words and eavesdropping on words not intended for the listener. It should not be described as a general offence covering every form of location tracking or stalkerware.
- **Electronic Communications Act:** the source page refers to Article 100 of the older 2008 Act. The 2022 Croatian Electronic Communications Act (Official Gazette **76/2022**) places the confidentiality-of-electronic-communications provision in **Article 43**. Do not copy the old Article 100 reference as if it were the current Act.
- **Cybersecurity Act (Official Gazette 14/2024):** Croatia transposed the NIS2 framework through this Act. NIS2 duties apply to entities within its scope and categorisation; it is not a blanket penalty schedule for individual mobile users.

### 7.2 European Union

- **GDPR (Regulation (EU) 2016/679), Article 83:** the familiar maximum of **EUR 20 million or 4% of total worldwide annual turnover, whichever is higher**, applies to specified higher-tier infringements. It is not the automatic fine for every privacy incident.
- **NIS2 (Directive (EU) 2022/2555), Article 34:** for in-scope essential entities, the directive requires a maximum-fine level of at least **EUR 10 million or 2%** of worldwide annual turnover, whichever is higher, for specified infringements. For important entities, the corresponding minimum maximum is **EUR 7 million or 1.4%**. Actual enforcement depends on national implementation and the circumstances.
- **EU AI Act (Regulation (EU) 2024/1689), Article 5(1)(e):** prohibits specified AI practices that create or expand facial-recognition databases through untargeted scraping of facial images from the internet or CCTV footage. Article 99(3) provides a maximum fine of **EUR 35 million or 7%** for non-compliance with Article 5 prohibitions, whichever is higher.
- **Child Sexual Abuse Regulation / “Chat Control” policy debate:** do not reuse the source page's 2023-era status description as current. As of the research date, Regulation (EU) **2026/1881** provides a temporary and conditional derogation until **3 April 2028**; its text excludes interpersonal communications to which end-to-end encryption is or will be applied and excludes audio communications. The separate long-term proposal **2022/0155(COD)** was still the subject of interinstitutional negotiations in Council material dated November 2026. Treat this as a changing legislative file and date every status statement.
- **Dual-use exports:** Regulation (EU) 2021/821 is relevant to export controls for certain dual-use items, including some cyber-surveillance items. It does not mean that all research, possession, or discussion of spyware is automatically unlawful; the specific item, activity, destination, end user, and authorisation rules matter.

This section is a technical documentation reference, not legal advice. For a live legal dispute, confirm the consolidated law and obtain qualified advice in the relevant jurisdiction.

## 8. Defensive product recommendations

The source material suggests several safe, practical directions for Sentinel Shield PRO. These should be considered as roadmap items unless already implemented and independently verified:

1. **Evidence provenance panel:** show source API, timestamp, freshness, raw observation, and the rule that generated every alert.
2. **Cellular anomaly timeline:** plot serving-cell changes, technology changes, signal metrics, MCC/MNC, TAC/LAC, and subscription context over time.
3. **False-positive explanations:** for each cellular alert, list benign explanations and the extra evidence needed to increase confidence.
4. **OpenCellID enrichment status:** distinguish on-device cell identity from remote estimated coordinates; show lookup date, cell-identity match, sample/range metadata when available, and attribution.
5. **External forensic hand-off:** provide a user-controlled export checklist for qualified MVT/AndroidQF analysis without claiming the app itself performs that forensic scan.
6. **Stalkerware hygiene guide:** explain device-admin, accessibility, notification, usage-access, VPN, and account-session reviews, with safety advice for at-risk users.
7. **Breach and OSINT links:** offer optional links to reputable services while warning users not to upload sensitive information without consent.
8. **Jurisdiction-aware legal references:** link to official legislation, display the last review date, and avoid hardcoding penalty claims without a legal source and scope note.
9. **Privacy-by-design controls:** keep telemetry local by default; make remote AI or enrichment operations explicit, minimised, and transparent.
10. **Responsible alert language:** use “indicator”, “unusual observation”, and “requires verification” for heuristic RF patterns. Never state that a specific person or organisation is monitoring the user based on radio metrics alone.

## 9. Explicit non-goals

Sentinel Shield PRO must not:

- capture or intercept other subscribers' IMSI/IMEI identifiers;
- impersonate cellular base stations or transmit rogue radio signals;
- intercept calls, SMS, or third-party communications;
- claim to detect every IMSI catcher, spyware implant, SS7 exploit, or state-surveillance programme;
- identify the owner of an unknown BLE device from its signal alone;
- turn estimated cell coordinates into the user's exact location;
- present public OSINT matches as verified identity or compromise evidence;
- upload raw telemetry, identifiers, logs, or forensic artifacts without clear user action and disclosure.

## 10. Source and research references

### Primary source supplied for this addendum

- [SecHub Pro — Mobilna Sigurnost i Detekcija Praćenja](https://netsecviolations.netlify.app/) — captured and reviewed on 26 November 2026.

### Sentinel Shield PRO repository references

- [Sentinel Shield PRO repository](https://github.com/MarkoUzelac/Sentinel-shield-pro)
- `app/src/main/java/com/example/telemetry/ThreatEngine.kt`
- `app/src/main/java/com/example/telemetry/CellAnomalyDetector.kt`
- `app/src/main/java/com/example/repositories/SecurityRepository.kt`
- `docs/PRODUCTION_READINESS.md`

### Mobile forensics and cellular research

- [Amnesty International Security Lab — Pegasus research (16 July 2026)](https://securitylab.amnesty.org/latest/2026/07/inside-pegasus-the-evolution-of-the-worlds-most-notorious-spyware/)
- [MVT project](https://github.com/mvt-project/mvt)
- [MVT documentation](https://docs.mvt.re/en/stable/)
- [MVT Android forensic methodology](https://docs.mvt.re/en/stable/android/methodology/)
- [EFF Rayhunter repository](https://github.com/EFForg/rayhunter)
- [SnoopSnitch on Google Play](https://play.google.com/store/apps/details?id=de.srlabs.snoopsnitch)
- [AIMSICD repository](https://github.com/CellularPrivacy/Android-IMSI-Catcher-Detector)
- [OpenCellID API documentation](https://docs.opencellid.org/docs/api/overview)
- [OpenCellID cell-position and accuracy guidance](https://docs.opencellid.org/docs/help/troubleshooting)
- [ITU-T E.212 — International identification plan](https://www.itu.int/itu-t/recommendations/rec.aspx?rec=E.212) and [ITU shared MCC 901 assignments](https://www.itu.int/net/itu-t/inrdb/e212_901.aspx)

### Official legal sources

- [Croatian Criminal Code — Official Gazette 125/2011](https://narodne-novine.nn.hr/clanci/sluzbeni/2011_11_125_2498.html)
- [Croatian Electronic Communications Act — Official Gazette 76/2022](https://narodne-novine.nn.hr/clanci/sluzbeni/2022_07_76_1116.html)
- [Croatian Cybersecurity Act — Official Gazette 14/2024](https://narodne-novine.nn.hr/clanci/sluzbeni/2024_02_14_254.html)
- [GDPR — Regulation (EU) 2016/679](https://eur-lex.europa.eu/eli/reg/2016/679/oj)
- [NIS2 — Directive (EU) 2022/2555](https://eur-lex.europa.eu/eli/dir/2022/2555/oj)
- [EU AI Act — Regulation (EU) 2024/1689](https://eur-lex.europa.eu/eli/reg/2024/1689/oj)
- [Temporary CSAM derogation — Regulation (EU) 2026/1881](https://eur-lex.europa.eu/eli/reg/2026/1881/oj)
- [Council of the EU — CSA Regulation negotiation state of play, November 2026](https://data.consilium.europa.eu/doc/document/ST-13158-2026-INIT/en/pdf)
- [Dual-use export controls — Regulation (EU) 2021/821](https://eur-lex.europa.eu/eli/reg/2021/821/oj)

---

**Documentation status:** Prepared as a source-grounded README addendum. The saved SecHub Pro page was used as the primary content source; the legal and technical notes above were cross-checked against official legal texts and tool documentation available on 26 November 2026. No Sentinel Shield PRO code, APK, README, or GitHub commit was modified by creating this document.