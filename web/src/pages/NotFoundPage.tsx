import { Link } from "react-router-dom";
import { useLang } from "../i18n/LanguageContext";

export function NotFoundPage() {
  const { lang } = useLang();
  return (
    <div className="wrap page-hero">
      <h1>{lang === "en" ? "Page not found" : "Stranica nije pronađena"}</h1>
      <Link to="/">{lang === "en" ? "Return home" : "Natrag na početnu"}</Link>
    </div>
  );
}
