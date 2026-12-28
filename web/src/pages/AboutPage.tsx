import { HonestyBanner } from "../components/Layout";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { LINKS } from "../lib/links";

export function AboutPage() {
  const { lang } = useLang();
  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">UZIMAFiA. CORP / UZY LABS</p>
        <h1>{t(lang, "aboutTitle")}</h1>
        <p className="lede">
          {lang === "en"
            ? "This public site is published for Marko Uzelac. It combines the Sentinel Shield PRO product record, the UZY LABS studio portfolio, and a sourced research hub."
            : "Ova javna stranica objavljena je za Marka Uzelca. Spaja zapis proizvoda Sentinel Shield PRO, portfelj studija UZY LABS i istraživački hub s izvorima."}
        </p>
        <HonestyBanner />
      </header>
      <section className="section two">
        <article className="panel">
          <h2>{t(lang, "contact")}</h2>
          <p>Marko Uzelac</p>
          <p>UZY LABS / UZIMAFiA. CORP</p>
          <p>{t(lang, "location")}</p>
          <p>
            <a href={LINKS.email}>{LINKS.emailPlain}</a>
          </p>
          <p>
            <a href={LINKS.studio} target="_blank" rel="noreferrer">
              https://markouzelacuzy.com
            </a>
          </p>
          <p>
            <a href={LINKS.githubProfile} target="_blank" rel="noreferrer">
              https://github.com/MarkoUzelac
            </a>
          </p>
        </article>
        <article className="panel">
          <h2>{lang === "en" ? "What this site is not" : "Što ova stranica nije"}</h2>
          <ul className="list">
            <li>{lang === "en" ? "Not a live scanner and not a login product." : "Nije živi skener ni proizvod s prijavom."}</li>
            <li>{lang === "en" ? "Not a payment page. Studio sale notes link back to the original portfolio." : "Nije stranica za plaćanje. Studijske napomene o prodaji vode natrag na izvorni portfelj."}</li>
            <li>{lang === "en" ? "Not a substitute for MVT or professional incident response." : "Nije zamjena za MVT ni profesionalni odgovor na incident."}</li>
            <li>{lang === "en" ? "Not an official publication of Citizen Lab, Amnesty, Google, Kaspersky, Microsoft or Meta." : "Nije službena publikacija Citizen Laba, Amnestyja, Googlea, Kasperskyja, Microsofta ni Mete."}</li>
          </ul>
        </article>
      </section>
    </div>
  );
}
