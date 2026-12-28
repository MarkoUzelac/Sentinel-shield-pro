import { HonestyBanner } from "../components/Layout";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { LINKS } from "../lib/links";

const android = [
  { en: "Keep Android, Google Play system updates and browsers current.", hr: "Držite Android, Google Play system updateove i preglednike ažurnima." },
  { en: "Prefer GrapheneOS on supported Pixel hardware if you need a hardened Android baseline.", hr: "Preferirajte GrapheneOS na podržanom Pixel hardveru ako trebate očvrsnutu Android osnovu." },
  { en: "Disable 2G where the OS exposes the control. Legacy fallback is a documented downgrade path.", hr: "Isključite 2G gdje OS nudi tu kontrolu. Naslijeđeni pad mreže dokumentirani je put downgradea." },
  { en: "Do not open unexpected links. One-click chains still begin with a lure in many public cases.", hr: "Ne otvarajte neočekivane poveznice. Lanci s jednim klikom u mnogim javnim slučajevima i dalje počinju mamcem." },
  { en: "Review accessibility, device admin, notification access and sideloaded apps.", hr: "Pregledajte pristupačnost, administraciju uređaja, pristup obavijestima i sideloadane aplikacije." },
  { en: "Use a reputable DNS or VPN only with a clear operator. Sentinel can inspect some local network conditions; it cannot certify the path.", hr: "Koristite ugledni DNS ili VPN samo uz jasnog operatora. Sentinel može pregledati neke lokalne mrežne uvjete; ne može certificirati put." },
];

const ios = [
  { en: "Install iOS updates immediately. Several public zero-click chains were closed by Apple patches.", hr: "Odmah instalirajte iOS ažuriranja. Nekoliko javnih lanaca bez klika zatvoreno je Appleovim zakrpama." },
  { en: "Enable Lockdown Mode if you are at elevated risk. Apple and Citizen Lab said it blocked BLASTPASS.", hr: "Uključite Lockdown Mode ako ste pod povišenim rizikom. Apple i Citizen Lab naveli su da je blokirao BLASTPASS." },
  { en: "Treat unexpected calendar invitations, PassKit files and message attachments as untrusted parser input.", hr: "Neočekivane pozivnice kalendara, PassKit datoteke i privitke poruka tretirajte kao nepovjerljiv ulaz parsera." },
  { en: "Reboot regularly if you are a likely target. Some public implants were designed to be non-persistent.", hr: "Redovito ponovno pokrećite uređaj ako ste vjerojatna meta. Neki javni implantati dizajnirani su da ne budu postojani." },
  { en: "If you receive an Apple threat notification, preserve the device and seek specialist forensic help.", hr: "Ako primite Appleovu obavijest o prijetnji, sačuvajte uređaj i potražite specijalističku forenzičku pomoć." },
];

const forensic = [
  { en: "MVT is a consensual forensic toolkit for investigators, not a consumer self-scan and not a clean-device certificate.", hr: "MVT je forenzički alat uz pristanak za istražitelje, a ne potrošački self-scan ni certifikat čistog uređaja." },
  { en: "iOS sysdiagnose, crash logs and encrypted backups can hold traces that a live dashboard never sees.", hr: "iOS sysdiagnose, crash logovi i enkriptirane sigurnosne kopije mogu držati tragove koje živa nadzorna ploča nikad ne vidi." },
  { en: "Android forensic coverage is narrower. Missing artifacts are not evidence of safety.", hr: "Android forenzička pokrivenost je uža. Nedostajući artefakti nisu dokaz sigurnosti." },
  { en: "Public indicators of compromise miss newer campaigns. Absence of a known IOC is not clearance.", hr: "Javni indikatori kompromitacije propuštaju novije kampanje. Odsutnost poznatog IOC-a nije potvrda čistoće." },
];

export function DefensePage() {
  const { lang } = useLang();
  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{t(lang, "navDefense")}</p>
        <h1>{t(lang, "defenseTitle")}</h1>
        <p className="lede">
          {lang === "en"
            ? "Practical steps for Android and iOS users. These measures reduce risk. They do not make a phone immune to a current zero-click chain."
            : "Praktični koraci za korisnike Androida i iOS-a. Ove mjere smanjuju rizik. Ne čine telefon imunim na aktualni lanac bez klika."}
        </p>
        <HonestyBanner />
      </header>
      <section className="section two">
        <article className="panel">
          <h2>Android</h2>
          <ul className="list">
            {android.map((item) => (
              <li key={item.en}>{item[lang]}</li>
            ))}
          </ul>
        </article>
        <article className="panel">
          <h2>iOS</h2>
          <ul className="list">
            {ios.map((item) => (
              <li key={item.en}>{item[lang]}</li>
            ))}
          </ul>
        </article>
      </section>
      <section className="section">
        <h2>{lang === "en" ? "Forensic verification" : "Forenzička provjera"}</h2>
        <ul className="list">
          {forensic.map((item) => (
            <li key={item.en}>{item[lang]}</li>
          ))}
        </ul>
        <p>
          <a href={LINKS.mvt} target="_blank" rel="noreferrer">
            Mobile Verification Toolkit
          </a>
          {" · "}
          <a href={LINKS.mvtDocs} target="_blank" rel="noreferrer">
            MVT documentation
          </a>
        </p>
      </section>
    </div>
  );
}
