import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { LINKS } from "../lib/links";

const sources = [
  { label: "Citizen Lab", href: LINKS.citizenLab },
  { label: "Amnesty International Security Lab", href: LINKS.amnesty },
  { label: "Mobile Verification Toolkit", href: LINKS.mvt },
  { label: "Google Threat Analysis Group", href: LINKS.googleTag },
  { label: "Kaspersky Securelist / GReAT", href: LINKS.kaspersky },
  { label: "Microsoft Threat Intelligence", href: LINKS.microsoft },
  { label: "Meta Newsroom", href: LINKS.meta },
  { label: "Sentinel Shield PRO repository", href: LINKS.githubRepo },
  { label: "UZY LABS studio", href: LINKS.studio },
  { label: "CellGuardian", href: LINKS.cellguardian },
];

export function SourcesPage() {
  const { lang } = useLang();
  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{t(lang, "sources")}</p>
        <h1>{lang === "en" ? "Primary public sources" : "Primarni javni izvori"}</h1>
        <p className="lede">
          {lang === "en"
            ? "Research summaries on this site are derived from the organisations below. Follow the original reports for full technical and legal context."
            : "Sažeci istraživanja na ovoj stranici izvedeni su iz organizacija u nastavku. Za puni tehnički i pravni kontekst slijedite izvorna izvješća."}
        </p>
      </header>
      <ul className="list">
        {sources.map((source) => (
          <li key={source.href}>
            <a href={source.href} target="_blank" rel="noreferrer">
              {source.label}
            </a>
          </li>
        ))}
      </ul>
    </div>
  );
}
