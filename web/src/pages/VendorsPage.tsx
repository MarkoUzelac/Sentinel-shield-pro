import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { vendors } from "../data/vendors";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { deliveryLabel, platformLabel } from "../i18n/labels";

export function VendorsPage() {
  const { lang } = useLang();
  const [query, setQuery] = useState("");
  const [platform, setPlatform] = useState("any");
  const [delivery, setDelivery] = useState("any");

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return vendors.filter((vendor) => {
      const hay = `${vendor.name} ${vendor.product} ${vendor.summary.en} ${vendor.summary.hr}`.toLowerCase();
      const queryOk = !q || hay.includes(q);
      const platformOk = platform === "any" || vendor.platforms.includes(platform);
      const deliveryOk = delivery === "any" || vendor.delivery.includes(delivery);
      return queryOk && platformOk && deliveryOk;
    });
  }, [query, platform, delivery]);

  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{t(lang, "researchTitle")}</p>
        <h1>{t(lang, "vendors")}</h1>
        <p className="lede">
          {lang === "en"
            ? "Filter public dossiers by platform and delivery type. Each dossier cites the research that established the public record."
            : "Filtrirajte javne dosjee po platformi i vrsti isporuke. Svaki dosje navodi istraživanje koje je uspostavilo javni zapis."}
        </p>
      </header>
      <div className="filters" style={{ marginBottom: 16 }}>
        <input
          className="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder={lang === "en" ? "Search vendors" : "Pretraži dobavljače"}
        />
        <select className="search" value={platform} onChange={(e) => setPlatform(e.target.value)} aria-label={t(lang, "filterPlatform")}>
          <option value="any">{t(lang, "any")}</option>
          <option>iOS</option>
          <option>Android</option>
          <option>Windows</option>
          <option>Browser</option>
        </select>
        <select className="search" value={delivery} onChange={(e) => setDelivery(e.target.value)} aria-label={t(lang, "filterDelivery")}>
          <option value="any">{t(lang, "any")}</option>
          <option value="One-Click">{deliveryLabel(lang, "One-Click")}</option>
          <option value="Zero-Click">{deliveryLabel(lang, "Zero-Click")}</option>
          <option value="Network Injection">{deliveryLabel(lang, "Network Injection")}</option>
        </select>
      </div>
      {filtered.length === 0 ? (
        <div className="empty">{t(lang, "noResults")}</div>
      ) : (
        <div className="two">
          {filtered.map((vendor) => (
            <article className="card" key={vendor.id}>
              <div className="dossier-meta">
                <span className="tag">{vendor.origin[lang]}</span>
                {vendor.platforms.map((item) => (
                  <span className="chip" key={item}>
                    {platformLabel(lang, item)}
                  </span>
                ))}
                {vendor.delivery.map((item) => (
                  <span className="chip" key={item}>
                    {deliveryLabel(lang, item)}
                  </span>
                ))}
              </div>
              <h3>
                {vendor.name} — {vendor.product}
              </h3>
              <p className="muted">{vendor.summary[lang]}</p>
              <Link to={`/research/vendors/${vendor.id}`}>{t(lang, "readDossier")}</Link>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
