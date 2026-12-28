# Play Console submission guide · 1.0.6 (10006)

Answers and assets for the owner to enter in Play Console. **The app is not published.** Google rules below were read on 28 December 2026. Check the linked pages again before you submit.

## Price

**Recommended launch price: 5.99 EUR, one-time, tax included for Croatia.** The owner sets the final price in Play Console.

| Comparable paid app | Listed price |
| --- | --- |
| [WiFi Monitor Pro](https://play.google.com/store/apps/details?id=com.signalmonitoring.wifimonitoringpro) | 5.49 EUR |
| [NetMonitor Pro](https://play.google.com/store/apps/details?id=ru.v_a_v.netmonitorpro) | 5.99 USD |
| [Network Analyzer Pro](https://play.google.com/store/apps/details?id=net.techet.netanalyzer.an) | 3.99 USD |
| [Wifi Analyzer Pro](https://play.google.com/store/apps/details?id=info.wifianalyzer.pro) | 3.99 USD |

- 5.99 EUR sits at the top of this group. The app covers cellular, Wi-Fi, Bluetooth and GNSS in one place, but it is new and has no reviews. A higher price needs reviews first.
- A lower price is hard to raise without complaints. A sale can be run later from 5.99 EUR.
- Estimated proceeds for a sale in Croatia: 5.99 EUR less 25% VAT is about 4.79 EUR. Less the [10% service fee and 5% billing fee](https://support.google.com/googleplay/android-developer/answer/16954621) on the first 1M USD a year, about **4.07 EUR** remains before income tax. [Google charges and remits EU VAT](https://support.google.com/googleplay/android-developer/answer/138000).
- Play adds tax and converts the price per country. Check the Croatian and other EU prices it calculates, and correct them to 5.99 EUR where they differ.
- **Do not publish the app as free, even briefly.** [An app that was offered for free cannot become paid](https://support.google.com/googleplay/android-developer/answer/6334373).

## Store listing

| Field | English | Croatian |
| --- | --- | --- |
| Name | [title](../release/1.0.6/play/en-US/title.txt) | [title](../release/1.0.6/play/hr/title.txt) |
| Short description | [short](../release/1.0.6/play/en-US/short_description.txt) | [short](../release/1.0.6/play/hr/short_description.txt) |
| Full description | [full](../release/1.0.6/play/en-US/full_description.txt) | [full](../release/1.0.6/play/hr/full_description.txt) |
| Release notes | [10006](../release/1.0.6/play/en-US/changelogs/10006.txt) | [10006](../release/1.0.6/play/hr/changelogs/10006.txt) |

- Category: **Tools**. Contains ads: **No**. In-app purchases: **No**.
- Contact email: `kontakt@markouzelacuzy.com`, the address on the project site. Confirm that you receive mail there.
- Icon and feature graphic: [images](../release/1.0.6/play/en-US/images/).

### Screenshots to capture

The three images in the repository come from an older test build. Replace them with captures from the signed build on a real phone. Use portrait PNG or JPEG, 1080 pixels or wider, and hide your own location, network names and cell IDs.

1. Dashboard with live readings.
2. Radar with the ALL filter.
3. Intel → Towers with a serving cell.
4. Map at a public place, not your home.
5. Intel → Signal chart.
6. Command → VPN, disconnected.
7. Command → Permissions.

## Privacy policy URL

`https://markouzelac.github.io/Sentinel-shield-pro/legal/privacy.html`

The source is [site/legal/privacy.html](../site/legal/privacy.html). The same file is bundled in the app. GitHub Pages serves the `gh-pages` branch. After a policy change reaches `main`, the [policy workflow](../.github/workflows/pages.yml) copies it there. Do not switch Pages to another source without keeping this URL.

## Data safety

"Collected" on this form [means sent off the device](https://support.google.com/googleplay/android-developer/answer/10787469), including to a third party. UZY LABS receives nothing from this build, but the app does send data to third parties when some features are used. These answers are deliberately cautious.

| Question | Answer |
| --- | --- |
| Does the app collect or share required data types? | Yes |
| Is all collected data encrypted in transit? | Yes. HTTPS for lookups, WireGuard for the VPN |
| Can users create an account? | No, not in this build |
| Can users request deletion? | UZY LABS holds no user data. Users delete local data in the app or in Android Settings |

| Data type | Collected | Shared | Required | Purpose and reason |
| --- | --- | --- | --- | --- |
| Approximate location | Yes | Yes | Optional | App functionality. Map tile requests show the viewed area. Opt-in OpenCellID lookups send cell IDs |
| Precise location | Yes | Yes | Optional | App functionality. A close map view or a cell ID can describe an area smaller than 3 km² |
| Device or other IDs | Yes | Yes | Optional | App functionality. WARP setup sends a random install ID and device model to Cloudflare |

- Declare nothing for data that stays on the phone: Wi-Fi names, Bluetooth devices, SIM details, diagnostics and saved reports.
- A report that the user shares is a user-initiated transfer, not sharing.
- VPN traffic goes to the operator of the user's profile. UZY LABS cannot read it.
- These answers cover a build **without** `google-services.json`. Cloud sync or AI analysis needs new answers and an account deletion page.

## Content rating

Choose the **Utility, Productivity, Communication, or Other** category. Google assigns the rating after the questionnaire.

| Topic | Answer |
| --- | --- |
| Violence, sexual content, language, drugs, gambling | No |
| Users can communicate or share content with each other | No |
| Shares the user's location with other users | No |
| Digital purchases inside the app | No |
| Web browser or search engine | No |

## Other declarations

- **Target audience:** 18 and over. The app is not designed for children.
- **App access:** all features work without a login. Tell reviewers that readings need location permission, and that cell data needs a SIM.
- **Ads:** none.
- **Foreground service, location type:** "The user starts cell monitoring in the app or from the Cell Watch tile. The app records cell observations while the user moves and uses other apps. A notification stays visible and has a Stop button." Attach a short video that shows start, the notification and stop.
- **VpnService:** choose **Network-related tools**. Say that WireGuard is optional, traffic goes only to the operator in the user's profile, and the app shows a disclosure before the Android prompt. Attach a video of the disclosure, the prompt, connect and disconnect.
- **Not requested:** background location, SMS, call log, contacts, all-files access and query-all-packages.

### Review risks

1. [Google allows VpnService](https://support.google.com/googleplay/android-developer/answer/12564964) for apps with VPN as a core function and for listed exceptions. VPN is optional here, so approval is not certain. If Google rejects it, ship without the VPN feature.
2. The app registers WARP profiles through a Cloudflare endpoint made for Cloudflare's own client. Get permission for commercial use, or remove WARP setup and keep imported profiles only.
3. The project site also hosts research about commercial spyware. A reviewer who opens it may connect that topic with the app. Consider a separate site for the app.

## Signed bundle

A signed AAB does not exist yet. It needs the existing owner upload key.

| GitHub Actions setting | Kind |
| --- | --- |
| `KEYSTORE_BASE64` | Secret |
| `STORE_PASSWORD` | Secret |
| `KEY_PASSWORD` | Secret |
| `KEY_ALIAS` | Secret |
| `PRODUCTION_CERT_SHA256` | Variable. The upload certificate from Play Console |

The signing job uses an environment named `google-play`, which was not in the repository on 28 December 2026. Create it, limit it to `main` and add yourself as reviewer. See [signing setup](RELEASE_SIGNING_SETUP.md).

CI signs and verifies the bundle but keeps only reports, because artifacts in a public repository can be downloaded by other people. Build the file you upload with the [release runner](../scripts/runner/README.md) on your own Linux machine:

```bash
bash scripts/runner/sentinel-ci.sh release 1.0.6
```

## Owner steps, in order

1. Confirm the developer account, the payments profile and the trader details that Google shows to EU buyers.
2. Check that the package was never offered for free and that code 10006 is unused.
3. Compare the upload certificate with the existing key. Build the signed AAB.
4. Enter the listing, the policy URL and the answers above. Set 5.99 EUR and the countries.
5. Upload to internal testing. Install from Play on a real phone. Test permissions, monitoring, maps, export and VPN.
6. If the account is personal and was created after 13 November 2023, run a [closed test with 12 testers for 14 days](https://support.google.com/googleplay/android-developer/answer/14151465).
7. Read the pre-launch report. Capture the final screenshots. Submit for review with a staged rollout.
8. Revoke the two OpenCellID tokens that were published in the 1.0.5 debug APK.
