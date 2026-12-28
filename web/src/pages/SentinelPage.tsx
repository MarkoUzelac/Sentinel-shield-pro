import { Link } from "react-router-dom";
import { HonestyBanner } from "../components/Layout";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { LINKS } from "../lib/links";

const caps = [
  {
    title: { en: "Cellular", hr: "Mobilna mreža" },
    body: {
      en: "Serving and neighboring cell observations, MCC/MNC, cell identity and signal values Android exposes. Rogue-tower and IMSI-catcher language is limited to heuristic indicators.",
      hr: "Opservacije poslužujuće i susjednih ćelija, MCC/MNC, identitet ćelije i vrijednosti signala koje Android izlaže. Jezik o lažnim tornjevima i IMSI catcherima ograničen je na heurističke indikatore.",
    },
  },
  {
    title: { en: "Wi-Fi", hr: "Wi-Fi" },
    body: {
      en: "Nearby access-point observations used for evil-twin, deauthentication and encryption-downgrade heuristics. A matching pattern is not proof of an attack.",
      hr: "Opservacije obližnjih pristupnih točaka za heuristike evil twina, deautentikacije i pada enkripcije. Podudarni uzorak nije dokaz napada.",
    },
  },
  {
    title: { en: "Bluetooth / BLE", hr: "Bluetooth / BLE" },
    body: {
      en: "Nearby advertisements and unusual beacon or tracker proximity patterns, when Bluetooth permission and hardware allow the scan.",
      hr: "Obližnji oglasi i neuobičajeni uzorci blizine beacon/trackera, kada Bluetooth dozvola i hardver dopuštaju skeniranje.",
    },
  },
  {
    title: { en: "GNSS / GPS", hr: "GNSS / GPS" },
    body: {
      en: "Satellite and location diagnostics used for spoofing and jamming heuristics. Unavailable location permission means the check cannot run.",
      hr: "Satelitska i lokacijska dijagnostika za heuristike lažiranja i ometanja. Bez lokacijske dozvole provjera se ne može izvršiti.",
    },
  },
  {
    title: { en: "VPN / Network", hr: "VPN / mreža" },
    body: {
      en: "Local network audit, DNS and connection inspection, plus optional WireGuard/WARP controls. A VPN protects eligible traffic in transit; it does not make the phone anonymous.",
      hr: "Lokalni mrežni audit, pregled DNS-a i veza te opcionalne WireGuard/WARP kontrole. VPN štiti prikladan promet u prijenosu; ne čini telefon anonimnim.",
    },
  },
];

const architecture = [
  {
    en: "Native Android app in Kotlin and Jetpack Compose. Package identity documented as com.uzylabs.sentinelshield.prosec. Minimum Android 7.0 (API 24); target SDK 36 in current source.",
    hr: "Izvorna Android aplikacija u Kotlinu i Jetpack Composeu. Identitet paketa dokumentiran kao com.uzylabs.sentinelshield.prosec. Minimalni Android 7.0 (API 24); ciljni SDK 36 u trenutnom izvoru.",
  },
  {
    en: "Primary libraries named in project documentation: AndroidX, Room, WorkManager, MapLibre and WireGuard Tunnel.",
    hr: "Glavne biblioteke navedene u dokumentaciji projekta: AndroidX, Room, WorkManager, MapLibre i WireGuard Tunnel.",
  },
  {
    en: "Five primary destinations: Dashboard, Radar, Map, Intel and Command. Intel covers towers, stream, anomalies, GNSS, BLE, Wi-Fi, signal history, network audit and device security review.",
    hr: "Pet glavnih odredišta: Dashboard, Radar, Map, Intel i Command. Intel pokriva tornjeve, stream, anomalije, GNSS, BLE, Wi-Fi, povijest signala, mrežni audit i pregled sigurnosti uređaja.",
  },
  {
    en: "Evidence export writes CSV/JSON observations with a SHA-256 digest. Missing telemetry is reported as unavailable, not as a clean result.",
    hr: "Izvoz dokaza zapisuje CSV/JSON opservacije sa SHA-256 sažetkom. Nedostajuća telemetrija prijavljuje se kao nedostupna, a ne kao čist rezultat.",
  },
];

const hardening = [
  { en: "Install OS and app updates promptly. Mercenary exploit chains are patched at the platform layer.", hr: "Pravovremeno instalirajte ažuriranja OS-a i aplikacija. Lanci plaćeničkih eksploita krpaju se na razini platforme." },
  { en: "Grant only the permissions needed for the checks you intend to use. Location and phone state unlock cellular identity; Bluetooth unlocks BLE.", hr: "Dodijelite samo dozvole potrebne za provjere koje namjeravate koristiti. Lokacija i stanje telefona otključavaju identitet ćelije; Bluetooth otključava BLE." },
  { en: "Prefer modern cellular generations. Where the phone allows it, disable 2G to reduce legacy downgrade exposure.", hr: "Preferirajte moderne mobilne generacije. Gdje telefon to dopušta, isključite 2G kako biste smanjili izloženost naslijeđenom padu mreže." },
  { en: "Review device-admin apps, accessibility services, notification access and unknown VPN profiles.", hr: "Pregledajte aplikacije za administraciju uređaja, usluge pristupačnosti, pristup obavijestima i nepoznate VPN profile." },
  { en: "Treat sideloaded APKs and unexpected links as high-risk. Verify any historical debug APK checksum before considering a test install.", hr: "Sideloadane APK-ove i neočekivane poveznice tretirajte kao visokorizične. Provjerite kontrolni zbroj povijesnog debug APK-a prije testne instalacije." },
  { en: "Use encrypted messengers and a screen lock. Reboot the phone if you are in a higher-risk role; some implants do not survive reboot.", hr: "Koristite enkriptirane glasnike i zaključavanje zaslona. Ponovno pokrenite telefon ako ste u ulozi višeg rizika; neki implantati ne prežive ponovno pokretanje." },
  { en: "If mercenary spyware is a realistic concern, seek specialist forensic help and MVT. Do not treat a quiet Sentinel dashboard as clearance.", hr: "Ako je plaćenički špijunski softver realna briga, potražite specijalističku forenzičku pomoć i MVT. Tihu Sentinel nadzornu ploču nemojte tretirati kao potvrdu čistoće." },
];

export function SentinelPage() {
  const { lang } = useLang();
  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">UZY LABS · Android</p>
        <h1>Sentinel Shield PRO</h1>
        <p className="lede">{t(lang, "versionNote")}</p>
        <div className="actions">
          <Link className="btn" to="/download">
            {lang === "en" ? "Download" : "Preuzimanje"}
          </Link>
          <a className="btn-ghost" href={LINKS.githubRepo} target="_blank" rel="noreferrer">
            {t(lang, "github")}
          </a>
          <a className="btn-quiet" href={LINKS.githubReleases} target="_blank" rel="noreferrer">
            {t(lang, "releases")}
          </a>
          <a className="btn-quiet" href={LINKS.studio} target="_blank" rel="noreferrer">
            {t(lang, "studioLink")}
          </a>
        </div>
        <HonestyBanner />
        <p className="muted">{t(lang, "releaseHonesty")}</p>
      </header>

      <section className="section">
        <h2>{t(lang, "capabilities")}</h2>
        <div className="cap-grid">
          {caps.map((cap) => (
            <article className="card" key={cap.title.en}>
              <h3>{cap.title[lang]}</h3>
              <p className="muted">{cap.body[lang]}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="section">
        <h2>{t(lang, "architecture")}</h2>
        <ul className="list">
          {architecture.map((item) => (
            <li key={item.en}>{item[lang]}</li>
          ))}
        </ul>
      </section>

      <section className="section">
        <h2>{t(lang, "hardening")}</h2>
        <ol className="list">
          {hardening.map((item) => (
            <li key={item.en}>{item[lang]}</li>
          ))}
        </ol>
      </section>
    </div>
  );
}
