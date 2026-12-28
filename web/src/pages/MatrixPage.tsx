import { useMemo, useState } from "react";
import { matrixRows } from "../data/matrix";
import { useLang } from "../i18n/LanguageContext";
import { t } from "../i18n/copy";
import { deliveryLabel, platformLabel } from "../i18n/labels";

export function MatrixPage() {
  const { lang } = useLang();
  const [vendor, setVendor] = useState("any");
  const [platform, setPlatform] = useState("any");
  const [delivery, setDelivery] = useState("any");
  const [year, setYear] = useState("any");

  const vendors = [...new Set(matrixRows.map((row) => row.vendor))];
  const vendorLabel = (value: string) =>
    lang === "hr" && value === "Kaspersky GReAT (unattributed)"
      ? "Kaspersky GReAT (bez atribucije)"
      : value;
  const years = [...new Set(matrixRows.map((row) => row.year))].sort();

  const rows = useMemo(
    () =>
      matrixRows.filter((row) => {
        return (
          (vendor === "any" || row.vendor === vendor) &&
          (platform === "any" || row.platform === platform) &&
          (delivery === "any" || row.delivery === delivery) &&
          (year === "any" || String(row.year) === year)
        );
      }),
    [vendor, platform, delivery, year],
  );

  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{t(lang, "matrix")}</p>
        <h1>{lang === "en" ? "Filterable threat matrix" : "Matrica prijetnji s filtrima"}</h1>
        <p className="lede">
          {lang === "en"
            ? "Public events only. Filter by vendor, platform, delivery type and year."
            : "Samo javni događaji. Filtrirajte po dobavljaču, platformi, vrsti isporuke i godini."}
        </p>
      </header>
      <div className="filters" style={{ marginBottom: 16 }}>
        <select className="search" value={vendor} onChange={(e) => setVendor(e.target.value)} aria-label={t(lang, "filterVendor")}>
          <option value="any">{t(lang, "any")}</option>
          {vendors.map((item) => (
            <option key={item} value={item}>
              {vendorLabel(item)}
            </option>
          ))}
        </select>
        <select className="search" value={platform} onChange={(e) => setPlatform(e.target.value)} aria-label={t(lang, "filterPlatform")}>
          <option value="any">{t(lang, "any")}</option>
          <option value="Android">Android</option>
          <option value="iOS">iOS</option>
          <option value="Cross-platform">{platformLabel(lang, "Cross-platform")}</option>
          <option value="Windows">Windows</option>
        </select>
        <select className="search" value={delivery} onChange={(e) => setDelivery(e.target.value)} aria-label={t(lang, "filterDelivery")}>
          <option value="any">{t(lang, "any")}</option>
          <option value="One-Click">{deliveryLabel(lang, "One-Click")}</option>
          <option value="Zero-Click">{deliveryLabel(lang, "Zero-Click")}</option>
          <option value="Network Injection">{deliveryLabel(lang, "Network Injection")}</option>
        </select>
        <select className="search" value={year} onChange={(e) => setYear(e.target.value)} aria-label={t(lang, "filterYear")}>
          <option value="any">{t(lang, "any")}</option>
          {years.map((item) => (
            <option key={item}>{item}</option>
          ))}
        </select>
      </div>
      {rows.length === 0 ? (
        <div className="empty">{t(lang, "noResults")}</div>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>{t(lang, "year")}</th>
                <th>{t(lang, "vendor")}</th>
                <th>{t(lang, "platform")}</th>
                <th>{t(lang, "delivery")}</th>
                <th>{t(lang, "event")}</th>
                <th>{t(lang, "source")}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.id}>
                  <td>{row.year}</td>
                  <td>{vendorLabel(row.vendor)}</td>
                  <td>{platformLabel(lang, row.platform)}</td>
                  <td>{deliveryLabel(lang, row.delivery)}</td>
                  <td>
                    <strong>{row.title[lang]}</strong>
                    <div className="muted small">{row.summary[lang]}</div>
                  </td>
                  <td>
                    <a href={row.sourceHref} target="_blank" rel="noreferrer">
                      {row.sourceLabel}
                    </a>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
