import { useState } from "react";
import { NavLink, Outlet } from "react-router-dom";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { LINKS } from "../lib/links";

const nav = [
  { to: "/", key: "navHome" as const },
  { to: "/sentinel", key: "navSentinel" as const },
  { to: "/download", key: "navDownload" as const },
  { to: "/research", key: "navResearch" as const },
  { to: "/studio", key: "navStudio" as const },
  { to: "/defense", key: "navDefense" as const },
  { to: "/about", key: "navAbout" as const },
];

export function Layout() {
  const { lang, setLang } = useLang();
  const [open, setOpen] = useState(false);

  return (
    <div className="shell">
      <a className="skip" href="#content">
        {t(lang, "skip")}
      </a>
      <header className="site-header">
        <div className="wrap header-inner">
          <NavLink to="/" className="brand" onClick={() => setOpen(false)}>
            <strong>{t(lang, "brandKicker")}</strong>
            <span>{t(lang, "brandSub")}</span>
          </NavLink>
          <nav className={`nav ${open ? "open" : ""}`} aria-label={t(lang, "navPrimary")}>
            {nav.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.to === "/"}
                className={({ isActive }) => (isActive ? "active" : undefined)}
                onClick={() => setOpen(false)}
              >
                {t(lang, item.key)}
              </NavLink>
            ))}
          </nav>
          <div className="header-tools">
            <div className="lang-switch" role="group" aria-label={t(lang, "language")}>
              <button type="button" aria-pressed={lang === "en"} onClick={() => setLang("en")}>
                EN
              </button>
              <button type="button" aria-pressed={lang === "hr"} onClick={() => setLang("hr")}>
                HR
              </button>
            </div>
            <button className="menu-btn" type="button" onClick={() => setOpen((v) => !v)} aria-expanded={open}>
              {open ? t(lang, "closeMenu") : t(lang, "menu")}
            </button>
          </div>
        </div>
      </header>
      <main id="content">
        <Outlet />
      </main>
      <footer className="footer">
        <div className="wrap footer-grid">
          <div>
            <p className="kicker">UZIMAFiA. CORP / UZY LABS</p>
            <p>{t(lang, "footerNote")}</p>
            <p className="small">{t(lang, "honesty")}</p>
          </div>
          <div>
            <p>
              <a href={LINKS.studio} target="_blank" rel="noreferrer">
                markouzelacuzy.com
              </a>
            </p>
            <p>
              <a href={LINKS.githubRepo} target="_blank" rel="noreferrer">
                Sentinel Shield PRO GitHub
              </a>
            </p>
            <p>
              <a href={LINKS.githubReleases} target="_blank" rel="noreferrer">
                GitHub Releases
              </a>
            </p>
            <p>
              <a href={LINKS.downloadPage}>
                {lang === "en" ? "Download page" : "Stranica za preuzimanje"}
              </a>
            </p>
            <p>
              <a href={LINKS.privacy}>
                {lang === "en" ? "Privacy policy" : "Pravila privatnosti"}
              </a>
            </p>
            <p>
              <a href={LINKS.githubProfile} target="_blank" rel="noreferrer">
                github.com/MarkoUzelac
              </a>
            </p>
          </div>
          <div>
            <p>Marko Uzelac</p>
            <p>{t(lang, "location")}</p>
            <p>
              <a href={LINKS.email}>{LINKS.emailPlain}</a>
            </p>
            <p>
              <a href={LINKS.githubUzima} target="_blank" rel="noreferrer">
                UZIMAFIA.CORP
              </a>
            </p>
          </div>
        </div>
      </footer>
    </div>
  );
}

export function HonestyBanner() {
  const { lang } = useLang();
  return (
    <aside className="honesty">
      <strong>{t(lang, "honestyTitle")}. </strong>
      {t(lang, "honesty")}
    </aside>
  );
}
