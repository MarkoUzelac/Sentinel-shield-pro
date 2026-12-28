import { Link, useParams } from "react-router-dom";
import { vendors } from "../data/vendors";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { deliveryLabel } from "../i18n/labels";

export function VendorDetailPage() {
  const { lang } = useLang();
  const { id } = useParams();
  const vendor = vendors.find((item) => item.id === id);

  if (!vendor) {
    return (
      <div className="wrap page-hero">
        <h1>{lang === "en" ? "Dossier not found" : "Dosje nije pronađen"}</h1>
        <Link to="/research/vendors">{t(lang, "backToVendors")}</Link>
      </div>
    );
  }

  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{vendor.origin[lang]}</p>
        <h1>
          {vendor.name} — {vendor.product}
        </h1>
        <p className="lede">{vendor.summary[lang]}</p>
        <div className="dossier-meta">
          {vendor.platforms.map((item) => (
            <span className="tag" key={item}>
              {item}
            </span>
          ))}
          {vendor.delivery.map((item) => (
            <span className="chip" key={item}>
              {deliveryLabel(lang, item)}
            </span>
          ))}
        </div>
      </header>
      <section className="section">
        <h2>{lang === "en" ? "Public findings" : "Javni nalazi"}</h2>
        <ul className="list">
          {vendor.findings.map((item) => (
            <li key={item.en}>{item[lang]}</li>
          ))}
        </ul>
      </section>
      <section className="section">
        <h2>{t(lang, "sources")}</h2>
        <ul className="list">
          {vendor.sources.map((source) => (
            <li key={source.href}>
              <a href={source.href} target="_blank" rel="noreferrer">
                {source.label}
              </a>
            </li>
          ))}
        </ul>
        <p>
          <Link to="/research/vendors">{t(lang, "backToVendors")}</Link>
        </p>
      </section>
    </div>
  );
}
