import { HonestyBanner } from "../components/Layout";
import { useLang } from "../i18n/LanguageContext";
import { LINKS } from "../lib/links";

const facts = [
  { label: { en: "Package", hr: "Paket" }, value: "com.uzylabs.sentinelshield.prosec" },
  { label: { en: "Version", hr: "Verzija" }, value: "1.0.5 · versionCode 10005" },
  { label: { en: "Android", hr: "Android" }, value: "7.0 or newer (API 24+)" },
  { label: { en: "Size", hr: "Veličina" }, value: "91,028,673 bytes" },
  {
    label: { en: "SHA-256", hr: "SHA-256" },
    value: "859d7e5e90748c6bc8fdbcf562a0d21d22b64505e7e22bcffebe1c04357a8a12",
  },
  {
    label: { en: "Signer", hr: "Potpisnik" },
    value: "CN=Android Debug · 8ee04b7a7bad02422e11b2a38e59b88036d5614f0de149fa2744d9a936ba671a",
  },
];

export function DownloadPage() {
  const { lang } = useLang();
  const en = lang === "en";

  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">UZY LABS · Android</p>
        <h1>{en ? "Download" : "Preuzimanje"}</h1>
        <p className="lede">
          {en
            ? "The only public installable file is the historical 1.0.5 debug test APK. Version 1.0.6 is a Google Play candidate and is not published."
            : "Jedina javna datoteka za instalaciju je povijesni 1.0.5 debug testni APK. Verzija 1.0.6 je kandidat za Google Play i nije objavljena."}
        </p>
        <HonestyBanner />
      </header>

      <section className="section">
        <article className="card warn-card">
          <h2>{en ? "Test build, not a production release" : "Testna, a ne produkcijska verzija"}</h2>
          <p className="muted">
            {en
              ? "This APK is signed with the Android debug certificate. It will not update an installation signed with a different key. Install it only on a phone you control, and only after the checksum matches."
              : "Ovaj APK potpisan je Android debug certifikatom. Neće ažurirati instalaciju potpisanu drugim ključem. Instalirajte ga samo na telefon koji kontrolirate i tek nakon što se kontrolni zbroj podudara."}
          </p>
        </article>
      </section>

      <section className="section">
        <h2>{en ? "1.0.5 debug APK" : "1.0.5 debug APK"}</h2>
        <div className="actions">
          <a className="btn" href={LINKS.debugApk}>
            {en ? "Download 1.0.5 debug APK" : "Preuzmi 1.0.5 debug APK"}
          </a>
          <a className="btn-ghost" href={LINKS.debugChecksum}>
            {en ? "SHA-256 checksum" : "SHA-256 kontrolni zbroj"}
          </a>
          <a className="btn-quiet" href={LINKS.downloadPage}>
            {en ? "Static download page" : "Statička stranica za preuzimanje"}
          </a>
        </div>
        <dl className="facts">
          {facts.map((fact) => (
            <div key={fact.label.en} className="fact">
              <dt>{fact.label[lang]}</dt>
              <dd className="mono">{fact.value}</dd>
            </div>
          ))}
        </dl>
      </section>

      <section className="section two">
        <article className="panel">
          <h2>{en ? "Verify, then install" : "Provjeri, zatim instaliraj"}</h2>
          <ol className="list">
            <li>{en ? "Download the APK and the checksum file." : "Preuzmite APK i datoteku kontrolnog zbroja."}</li>
            <li>
              {en
                ? "On Linux or macOS, run sha256sum -c SHA256SUMS-1.0.5-debug.txt beside the APK."
                : "Na Linuxu ili macOS-u pokrenite sha256sum -c SHA256SUMS-1.0.5-debug.txt uz APK."}
            </li>
            <li>
              {en
                ? "On Windows PowerShell, run Get-FileHash .\\SentinelShieldPRO-1.0.5-debug.apk -Algorithm SHA256 and compare the hash."
                : "U Windows PowerShellu pokrenite Get-FileHash .\\SentinelShieldPRO-1.0.5-debug.apk -Algorithm SHA256 i usporedite hash."}
            </li>
            <li>
              {en
                ? "Open the APK on the phone. Allow installs from that browser or file manager for this install only."
                : "Otvorite APK na telefonu. Dopustite instalaciju iz tog preglednika ili upravitelja datoteka samo za ovu instalaciju."}
            </li>
            <li>
              {en
                ? "Install Sentinel Shield PRO, then turn unknown-app installs off again."
                : "Instalirajte Sentinel Shield PRO, zatim ponovno isključite instalacije nepoznatih aplikacija."}
            </li>
          </ol>
        </article>
        <article className="panel">
          <h2>{en ? "What is not offered" : "Što se ne nudi"}</h2>
          <ul className="list">
            <li>
              {en
                ? "No production-signed 1.0.5 or 1.0.6 APK is published."
                : "Nije objavljen produkcijski potpisani APK verzije 1.0.5 ni 1.0.6."}
            </li>
            <li>
              {en
                ? "Google Play does not yet list Sentinel Shield PRO."
                : "Google Play još ne prikazuje Sentinel Shield PRO."}
            </li>
            <li>
              {en
                ? "GitHub Releases currently lists no published packages."
                : "GitHub Releases trenutno ne prikazuje objavljene pakete."}
            </li>
            <li>
              {en
                ? "A quiet dashboard after install is not proof that a phone is clean."
                : "Tiha nadzorna ploča nakon instalacije nije dokaz da je telefon čist."}
            </li>
          </ul>
          <p>
            <a href={LINKS.privacy}>{en ? "Privacy policy" : "Pravila privatnosti"}</a>
          </p>
          <p>
            <a href={LINKS.githubRepo} target="_blank" rel="noreferrer">
              {en ? "Source repository" : "Izvorni repozitorij"}
            </a>
          </p>
        </article>
      </section>
    </div>
  );
}
