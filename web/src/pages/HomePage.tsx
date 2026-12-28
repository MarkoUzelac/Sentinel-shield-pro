import { Link } from "react-router-dom";
import { HonestyBanner } from "../components/Layout";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { LINKS } from "../lib/links";

export function HomePage() {
  const { lang } = useLang();
  return (
    <>
      <section className="wrap hero">
        <div>
          <p className="kicker">{t(lang, "homeKicker")}</p>
          <h1>{t(lang, "homeTitle")}</h1>
          <p className="lede">{t(lang, "homeLede")}</p>
          <div className="actions">
            <Link className="btn" to="/sentinel">
              {t(lang, "exploreSentinel")}
            </Link>
            <Link className="btn-ghost" to="/download">
              {lang === "en" ? "Download the test APK" : "Preuzmi testni APK"}
            </Link>
            <Link className="btn-quiet" to="/research">
              {t(lang, "exploreResearch")}
            </Link>
            <Link className="btn-quiet" to="/studio">
              {t(lang, "exploreStudio")}
            </Link>
          </div>
          <HonestyBanner />
        </div>
        <div className="radar" aria-hidden="true" />
      </section>

      <section className="wrap section">
        <div className="three">
          <article className="card">
            <p className="kicker">01</p>
            <h3>Sentinel Shield PRO</h3>
            <p className="muted">
              {lang === "en"
                ? "Android telemetry for cellular, Wi-Fi, Bluetooth, GNSS and VPN/network observations. Version v1.0.6 source, MIT License."
                : "Android telemetrija za mobilne, Wi-Fi, Bluetooth, GNSS i VPN/mrežne opservacije. Izvor verzije v1.0.6, MIT licenca."}
            </p>
            <Link to="/sentinel">{lang === "en" ? "Product overview" : "Pregled proizvoda"}</Link>
          </article>
          <article className="card">
            <p className="kicker">02</p>
            <h3>{t(lang, "researchTitle")}</h3>
            <p className="muted">{t(lang, "researchLede")}</p>
            <Link to="/research">{lang === "en" ? "Open the hub" : "Otvori hub"}</Link>
          </article>
          <article className="card">
            <p className="kicker">03</p>
            <h3>{t(lang, "studioTitle")}</h3>
            <p className="muted">{t(lang, "studioLede")}</p>
            <a href={LINKS.studio} target="_blank" rel="noreferrer">
              {t(lang, "originalStudio")}
            </a>
          </article>
        </div>
      </section>
    </>
  );
}
