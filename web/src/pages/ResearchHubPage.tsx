import { Link } from "react-router-dom";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";

const cards = [
  { to: "/research/vendors", key: "vendors" as const, n: "01" },
  { to: "/research/exploits", key: "exploits" as const, n: "02" },
  { to: "/research/killchain", key: "killchain" as const, n: "03" },
  { to: "/research/matrix", key: "matrix" as const, n: "04" },
  { to: "/defense", key: "navDefense" as const, n: "05" },
  { to: "/research/sources", key: "sources" as const, n: "06" },
];

export function ResearchHubPage() {
  const { lang } = useLang();
  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">Citizen Lab · Amnesty Tech · Google TAG · Kaspersky GReAT · Microsoft · Meta</p>
        <h1>{t(lang, "researchTitle")}</h1>
        <p className="lede">{t(lang, "researchLede")}</p>
      </header>
      <section className="section">
        <div className="three">
          {cards.map((card) => (
            <Link className="card" key={card.to} to={card.to} style={{ textDecoration: "none", color: "inherit" }}>
              <p className="kicker">{card.n}</p>
              <h3>{t(lang, card.key)}</h3>
            </Link>
          ))}
        </div>
      </section>
    </div>
  );
}
