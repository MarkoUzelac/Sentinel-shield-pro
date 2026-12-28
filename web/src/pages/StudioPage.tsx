import { useMemo, useState } from "react";
import { packages, projects, type ProjectCategory } from "../data/portfolio";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { statusLabel } from "../i18n/labels";
import { LINKS } from "../lib/links";

const categories: Array<ProjectCategory | "all" | "sale"> = [
  "all",
  "sale",
  "Web & AI",
  "Security",
  "Networks",
  "E-Commerce",
  "Community",
  "Audio",
  "Demo",
];

function categoryLabel(lang: "en" | "hr", category: (typeof categories)[number]) {
  if (category === "all") return t(lang, "all");
  if (category === "sale") return t(lang, "forSale");
  const map: Record<ProjectCategory, { en: string; hr: string }> = {
    "Web & AI": { en: "Web & AI", hr: "Web i AI" },
    Security: { en: "Security", hr: "Sigurnost" },
    Networks: { en: "Networks", hr: "Mreže" },
    "E-Commerce": { en: "E-Commerce", hr: "E-trgovina" },
    Community: { en: "Community", hr: "Zajednica" },
    Audio: { en: "Audio", hr: "Audio i glazba" },
    Demo: { en: "Educational demo", hr: "Edukativni demo" },
  };
  return map[category][lang];
}

export function StudioPage() {
  const { lang } = useLang();
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState<(typeof categories)[number]>("all");

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return projects.filter((project) => {
      const catOk =
        category === "all" ||
        (category === "sale" && project.forSale) ||
        project.category === category;
      if (!catOk) return false;
      if (!q) return true;
      const hay = `${project.title} ${project.domain} ${project.desc.en} ${project.desc.hr} ${project.tags.join(" ")}`.toLowerCase();
      return hay.includes(q);
    });
  }, [query, category]);

  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{lang === "en" ? "UZY LABS · Poreč, Croatia" : "UZY LABS · Poreč, Hrvatska"}</p>
        <h1>{t(lang, "studioTitle")}</h1>
        <p className="lede">{t(lang, "studioLede")}</p>
        <p className="muted">{t(lang, "attribution")}</p>
        <div className="actions">
          <a className="btn" href={LINKS.studio} target="_blank" rel="noreferrer">
            {t(lang, "originalStudio")}
          </a>
          <a className="btn-ghost" href={LINKS.email}>
            {LINKS.emailPlain}
          </a>
        </div>
      </header>

      <section className="section">
        <p className="lede">
          {lang === "en"
            ? "Independent studio and technology laboratory of Marko Uzelac. Finished digital products, web platforms, security and audio systems are listed on the studio site for buyout, white-label licence or customisation."
            : "Neovisni studio i tehnološki laboratorij Marka Uzelca. Gotovi digitalni proizvodi, web platforme, sigurnosni i audio sustavi na studijskoj su stranici navedeni za otkup, white-label licencu ili prilagodbu."}
        </p>
        <div className="stat-grid">
          <div className="stat">
            <b>7</b>
            <span>{lang === "en" ? "Active sites listed on the studio homepage" : "Aktivnih stranica navedenih na studijskoj početnoj"}</span>
          </div>
          <div className="stat">
            <b>EU/GDPR</b>
            <span>{lang === "en" ? "Studio compliance claim" : "Studijska tvrdnja o usklađenosti"}</span>
          </div>
          <div className="stat">
            <b>24/7</b>
            <span>Cloudflare Edge</span>
          </div>
        </div>
      </section>

      <section className="section">
        <div className="section-head">
          <div>
            <p className="kicker">{lang === "en" ? "Ecosystem" : "Ekosustav"}</p>
            <h2>{lang === "en" ? "Studio projects" : "Studijski projekti"}</h2>
          </div>
          <input
            className="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={t(lang, "searchProjects")}
          />
        </div>
        <div className="filters" style={{ marginBottom: 16 }}>
          {categories.map((item) => (
            <button
              key={item}
              type="button"
              className="filter"
              aria-pressed={category === item}
              onClick={() => setCategory(item)}
            >
              {categoryLabel(lang, item)}
            </button>
          ))}
        </div>
        {filtered.length === 0 ? (
          <div className="empty">{t(lang, "noResults")}</div>
        ) : (
          <div className="two">
            {filtered.map((project) => (
              <article className="card" key={project.no}>
                <div className="dossier-meta">
                  <span className="mono faint">
                    {project.no} / {categoryLabel(lang, project.category)}
                  </span>
                  <span className="tag">{statusLabel(lang, project.status)}</span>
                  {project.forSale ? <span className="chip">{t(lang, "forSale")}</span> : null}
                </div>
                <h3>{lang === "hr" && project.titleHr ? project.titleHr : project.title}</h3>
                <p className="mono small faint">{lang === "hr" && project.domainHr ? project.domainHr : project.domain}</p>
                <p className="muted">{project.desc[lang]}</p>
                <div className="actions">
                  {project.url ? (
                    <a className="btn-ghost" href={project.url} target="_blank" rel="noreferrer">
                      {t(lang, "visit")}
                    </a>
                  ) : (
                    <span className="small faint">{lang === "en" ? "No public URL listed" : "Nema navedenog javnog URL-a"}</span>
                  )}
                  {project.extraLinks?.map((link) => (
                    <a key={link.href} className="btn-quiet" href={link.href} target="_blank" rel="noreferrer">
                      {link.label[lang]}
                    </a>
                  ))}
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      <section className="section">
        <h2>{t(lang, "packages")}</h2>
        <div className="three">
          {packages.map((item) => (
            <article className="card" key={item.title.en}>
              <h3>{item.title[lang]}</h3>
              <p className="tag">{item.price[lang]}</p>
              <p className="muted">{item.body[lang]}</p>
            </article>
          ))}
        </div>
        <p className="muted small">
          {lang === "en"
            ? "Package prices and sale notes are reproduced from the public studio site. This research portal does not take payments."
            : "Cijene paketa i napomene o prodaji prenesene su s javne studijske stranice. Ovaj istraživački portal ne prima plaćanja."}
        </p>
      </section>

      <section className="section">
        <h2>{t(lang, "priorResearch")}</h2>
        <p className="lede">
          {lang === "en"
            ? "CellGuardian / SecHub Pro, already published by UZY LABS, covers mobile-security education, EU legal context under Article 143 of the Croatian Criminal Code and GDPR, and defensive references such as MVT, AIMSICD and Rayhunter. This hub extends that public research with sourced commercial-spyware dossiers and exploit-chain explainers."
            : "CellGuardian / SecHub Pro, koji je UZY LABS već objavio, pokriva edukaciju o mobilnoj sigurnosti, pravni kontekst EU-a uz članak 143. Kaznenog zakona RH i GDPR te obrambene reference poput MVT-a, AIMSICD-a i Rayhuntera. Ovaj hub proširuje to javno istraživanje dosjeima komercijalnog špijunskog softvera i objašnjenjima lanaca eksploatacije."}
        </p>
        <div className="actions">
          <a className="btn-ghost" href={LINKS.cellguardian} target="_blank" rel="noreferrer">
            cellguardian.online
          </a>
          <a className="btn-quiet" href={LINKS.cellguardianStatic} target="_blank" rel="noreferrer">
            {lang === "en" ? "Static edition" : "Statičko izdanje"}
          </a>
          <a className="btn-quiet" href={LINKS.signalMap} target="_blank" rel="noreferrer">
            Signal Map
          </a>
        </div>
      </section>
    </div>
  );
}
