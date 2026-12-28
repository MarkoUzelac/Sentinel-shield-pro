import { useState } from "react";
import { killStages, type ObserveLevel } from "../data/killchain";
import { HonestyBanner } from "../components/Layout";
import { useLang } from "../i18n/LanguageContext";

function levelLabel(lang: "en" | "hr", level: ObserveLevel) {
  if (level === "none") return lang === "en" ? "Cannot observe" : "Ne može promatrati";
  if (level === "limited") return lang === "en" ? "Limited indicators" : "Ograničeni indikatori";
  return lang === "en" ? "Relevant control" : "Relevantna kontrola";
}

export function KillChainPage() {
  const { lang } = useLang();
  const [active, setActive] = useState(killStages[0].id);
  const stage = killStages.find((item) => item.id === active) ?? killStages[0];

  return (
    <div className="wrap">
      <header className="page-hero">
        <p className="kicker">{lang === "en" ? "Detection surface" : "Površina detekcije"}</p>
        <h1>{lang === "en" ? "Exploit kill-chain explorer" : "Pregled lanca eksploatacije"}</h1>
        <p className="lede">
          {lang === "en"
            ? "Select a stage to see what on-device heuristics can observe, what forensic tools can examine later, and which OS mitigations actually reduce risk."
            : "Odaberite fazu da vidite što heuristike na uređaju mogu promatrati, što forenzički alati mogu kasnije pregledati i koje OS mjere stvarno smanjuju rizik."}
        </p>
        <HonestyBanner />
      </header>
      <section className="section killchain">
        <div className="stage-list">
          {killStages.map((item, index) => (
            <button
              key={item.id}
              type="button"
              className="stage-btn"
              aria-pressed={item.id === stage.id}
              onClick={() => setActive(item.id)}
            >
              <span className="mono faint">0{index + 1}</span>
              <div>{item.name[lang]}</div>
            </button>
          ))}
        </div>
        <div>
          <article className="panel" style={{ marginBottom: 12 }}>
            <h2>{stage.name[lang]}</h2>
            <p className="muted">{stage.what[lang]}</p>
          </article>
          <div className="observe-grid">
            <article className="observe">
              <h3>Sentinel Shield PRO</h3>
              <p className={`small level-${stage.sentinel.level}`}>{levelLabel(lang, stage.sentinel.level)}</p>
              <p className="muted small">{stage.sentinel.text[lang]}</p>
            </article>
            <article className="observe">
              <h3>{lang === "en" ? "Forensics (MVT, sysdiagnose, crash logs)" : "Forenzika (MVT, sysdiagnose, crash logovi)"}</h3>
              <p className={`small level-${stage.forensic.level}`}>{levelLabel(lang, stage.forensic.level)}</p>
              <p className="muted small">{stage.forensic.text[lang]}</p>
            </article>
            <article className="observe">
              <h3>{lang === "en" ? "OS mitigations" : "OS mjere"}</h3>
              <p className={`small level-${stage.os.level}`}>{levelLabel(lang, stage.os.level)}</p>
              <p className="muted small">{stage.os.text[lang]}</p>
            </article>
          </div>
        </div>
      </section>
    </div>
  );
}
