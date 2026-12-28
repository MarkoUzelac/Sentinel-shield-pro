import type { Localized } from "../lib/types";

export type ProjectCategory =
  | "Web & AI"
  | "Security"
  | "Networks"
  | "E-Commerce"
  | "Community"
  | "Audio"
  | "Demo";

export type Project = {
  no: string;
  title: string;
  titleHr?: string;
  domain: string;
  domainHr?: string;
  url: string;
  extraLinks?: { label: Localized; href: string }[];
  category: ProjectCategory;
  status: "LIVE" | "STAGING" | "PROTOTYPE" | "PREVIEW" | "DEMO";
  forSale: boolean;
  tags: string[];
  desc: Localized;
};

export const projects: Project[] = [
  {
    no: "01",
    title: "UZY LABS Portfolio & Web Infrastructure",
    titleHr: "UZY LABS Portfolio i web infrastruktura",
    domain: "markouzelacuzy.com",
    url: "https://markouzelacuzy.com",
    category: "Web & AI",
    status: "LIVE",
    forSale: true,
    tags: ["Cloudflare Pages", "Workers", "D1", "GDPR"],
    desc: {
      en: "Modular agency and product web platform on Cloudflare Pages + Workers + D1 with built-in inquiry backend, GDPR compliance and Phosphor design system.",
      hr: "Modularna portfeljna i poslovna web platforma na Cloudflare Pages + Workers + D1 infrastrukturi s ugrađenim kontakt sustavom, GDPR usklađenošću i Phosphor dizajnom.",
    },
  },
  {
    no: "02",
    title: "AuraLink Networks",
    domain: "auralinknetworks.com",
    url: "https://auralinknetworks.com",
    category: "Networks",
    status: "LIVE",
    forSale: true,
    tags: ["Wi-Fi", "Istria", "Apartments"],
    desc: {
      en: "Service platform and booking workflow for residential and hospitality Wi-Fi, LAN and VLAN installations in Istria (€50 on-site deposit, WhatsApp support).",
      hr: "Web platforma i sustav rezervacije terenskih Wi-Fi, LAN i VLAN mrežnih instalacija za apartmane, vile i poslovne prostore u Istri (predujam izlaska 50 €, WhatsApp podrška).",
    },
  },
  {
    no: "03",
    title: "CellGuardian",
    domain: "www.cellguardian.online",
    url: "https://www.cellguardian.online",
    extraLinks: [{ label: { en: "Static edition", hr: "Statičko izdanje" }, href: "https://sechubpro-uzy.pages.dev" }],
    category: "Security",
    status: "LIVE",
    forSale: true,
    tags: ["Mobile security", "Forensics", "EU"],
    desc: {
      en: "Mobile security review platform, digital artifact analysis and anti-tracking research. The public CellGuardian pages describe education, legal limits, and forensic references such as MVT.",
      hr: "Platforma za mobilni sigurnosni pregled, analizu digitalnih artefakata i istraživanje praćenja. Javne CellGuardian stranice opisuju edukaciju, pravna ograničenja i forenzičke reference poput MVT-a.",
    },
  },
  {
    no: "04",
    title: "Sentinel Shield PRO",
    domain: "github.com/MarkoUzelac/Sentinel-shield-pro",
    url: "https://github.com/MarkoUzelac/Sentinel-shield-pro",
    extraLinks: [{ label: { en: "Staging demo", hr: "Staging pregled" }, href: "https://sentinel-shield-pro-demo.pages.dev" }],
    category: "Security",
    status: "STAGING",
    forSale: true,
    tags: ["Android", "Kotlin", "Privacy"],
    desc: {
      en: "Kotlin Android privacy and network-security diagnostics app. Findings are heuristic indicators, not proof of spyware.",
      hr: "Android aplikacija u Kotlinu za dijagnostiku privatnosti i mrežne sigurnosti. Nalazi su heuristički indikatori, a ne dokaz špijunskog softvera.",
    },
  },
  {
    no: "05",
    title: "Signal Map / SignalVault™",
    domain: "signalmap-5fm.pages.dev",
    url: "https://signalmap-5fm.pages.dev",
    category: "Security",
    status: "LIVE",
    forSale: true,
    tags: ["Diagnostics", "Privacy", "Local analysis"],
    desc: {
      en: "Browser-side privacy, connection and security indicator diagnostics with no personal-data harvesting claimed by the project page.",
      hr: "Dijagnostika privatnosti, veze i sigurnosnih pokazatelja u pregledniku, bez prikupljanja osobnih podataka kako navodi stranica projekta.",
    },
  },
  {
    no: "06",
    title: "Istria Connect",
    domain: "istria-connect-platform.pages.dev",
    url: "https://istria-connect-platform.pages.dev",
    category: "Community",
    status: "LIVE",
    forSale: true,
    tags: ["Istria", "PWA", "Cloudflare D1"],
    desc: {
      en: "Local digital community and PWA connecting people, events and recommendations across Istria on Cloudflare Workers + D1.",
      hr: "Lokalna digitalna zajednica i PWA platforma za povezivanje ljudi, događanja i preporuka u Istri na Cloudflare Workers + D1 infrastrukturi.",
    },
  },
  {
    no: "07",
    title: "IstraMajstor",
      domain: "TypeScript web platform",
      domainHr: "TypeScript web platforma",
      url: "",
    category: "Community",
    status: "PROTOTYPE",
    forSale: true,
    tags: ["Marketplace", "Istria", "TypeScript"],
    desc: {
      en: "Local marketplace connecting tradespeople and clients in Istria. Listed on the studio site as a prototype without a public URL.",
      hr: "Lokalna platforma za povezivanje majstora i naručitelja u Istri. Na studijskoj stranici navedena kao prototip bez javnog URL-a.",
    },
  },
  {
    no: "08",
    title: "Velüra / Luxevelur",
    domain: "luxevelur.shop",
    url: "https://luxevelur.shop",
    category: "E-Commerce",
    status: "LIVE",
    forSale: true,
    tags: ["E-Commerce", "Shopify", "Workers"],
    desc: {
      en: "Luxury boutique storefront on Cloudflare Workers + D1 with editorial design and Shopify / CJ / Stripe integration notes from the studio listing.",
      hr: "Luksuzni boutique storefront na Cloudflare Workers + D1 arhitekturi s editorial dizajnom i podrškom za Shopify, CJ Dropshipping i Stripe prema studijskom popisu.",
    },
  },
  {
    no: "09",
    title: "AudioToyt",
    domain: "audiotoyt-pilot.pages.dev",
    url: "https://audiotoyt-pilot.pages.dev",
    category: "Audio",
    status: "STAGING",
    forSale: true,
    tags: ["Audio", "YouTube", "SaaS"],
    desc: {
      en: "SaaS tool for converting audio tracks into YouTube-ready videos with custom visuals for musicians and producers.",
      hr: "SaaS alat za pretvaranje audio zapisa u YouTube video s prilagođenim vizualima za glazbenike i producente.",
    },
  },
  {
    no: "10",
    title: "MasteringLocal.Pro",
    domain: "www.masteringlocal.pro",
    url: "https://www.masteringlocal.pro",
    category: "Audio",
    status: "STAGING",
    forSale: true,
    tags: ["DSP", "Mastering", "Web"],
    desc: {
      en: "Editorial web app and DSP concept for local audio mastering with a calm console interface.",
      hr: "Editorial web aplikacija i DSP koncept za lokalni audio mastering s mirnim sučeljem konzole.",
    },
  },
  {
    no: "11",
    title: "UZI-G BEATZ™ Producer Store",
    titleHr: "UZI-G BEATZ™ producer store",
    domain: "uzi-g-beatz-store-112.pages.dev",
    url: "https://uzi-g-beatz-store-112.pages.dev",
    category: "Audio",
    status: "LIVE",
    forSale: true,
    tags: ["Beat store", "MIDI", "Licenses"],
    desc: {
      en: "Producer storefront with a 15-track preview player, catalog browsing and licensing inquiry workflow. Studio copy says checkout stays locked until official announcement.",
      hr: "Producer store s preglednim playerom od 15 traka, katalogom i tijekom upita za licence. Studijski tekst navodi da naplata ostaje zaključana do službene objave.",
    },
  },
  {
    no: "12",
    title: "Faceless Automation Hub",
      domain: "TypeScript + Workers",
      domainHr: "TypeScript + Workers",
      url: "",
    category: "Web & AI",
    status: "PROTOTYPE",
    forSale: true,
    tags: ["Automation", "Webhooks", "Analytics"],
    desc: {
      en: "Workflow hub for Make/n8n webhooks, scheduling, analytics and email pipelines. Prototype, no public URL on the studio site.",
      hr: "Sustav za Make/n8n webhookove, zakazivanje, analitiku i e-mail tokove. Prototip, bez javnog URL-a na studijskoj stranici.",
    },
  },
  {
    no: "13",
    title: "Crypto Arbitrage & Market Engine",
    titleHr: "Crypto Arbitrage i tržišni engine",
      domain: "Python technical prototype",
      domainHr: "Python tehnički prototip",
      url: "",
    category: "Web & AI",
    status: "PROTOTYPE",
    forSale: true,
    tags: ["Python", "Market data", "Prototype"],
    desc: {
      en: "Technical prototype for monitoring exchange price feeds. The studio listing states there is no profit guarantee.",
      hr: "Tehnički prototip za praćenje cijena na burzama. Studijski popis navodi da nema jamstva profita.",
    },
  },
  {
    no: "14",
    title: "Veilward",
    domain: "veilward-demo.pages.dev",
    url: "https://veilward-demo.pages.dev",
    category: "Security",
    status: "PREVIEW",
    forSale: true,
    tags: ["Privacy", "Identity", "Web demo"],
    desc: {
      en: "Studio listing describes an interactive identity-protection demo. Visitors should treat the linked preview as a public demo URL from the portfolio.",
      hr: "Studijski popis opisuje interaktivni demo zaštite identiteta. Posjetitelji povezani pregled trebaju tretirati kao javni demo URL iz portfelja.",
    },
  },
  {
    no: "15",
    title: "CC Predictor",
    domain: "cc-predictor-landing.pages.dev",
    url: "https://cc-predictor-landing.pages.dev",
    category: "Demo",
    status: "DEMO",
    forSale: false,
    tags: ["Virtual chips", "Probability", "Education"],
    desc: {
      en: "Educational probability simulator using virtual chips only. The studio listing states there is no real money and that random games cannot be predicted.",
      hr: "Edukativni simulator vjerojatnosti samo s virtualnim žetonima. Studijski popis navodi da nema pravog novca i da se nasumične igre ne mogu predvidjeti.",
    },
  },
];

export const packages = [
  {
    title: { en: "Web platforms & Cloudflare systems", hr: "Web platforme i Cloudflare sustavi" },
    price: { en: "From €490 per scope", hr: "Od 490 € po opsegu" },
    body: {
      en: "Fast websites, Workers/D1 APIs, GDPR structure, SEO and custom business tools. Scope is confirmed in writing before work starts.",
      hr: "Brze web stranice, Workers/D1 API-ji, GDPR struktura, SEO i prilagođeni poslovni alati. Opseg se potvrđuje pisano prije početka rada.",
    },
  },
  {
    title: { en: "CellGuardian & AuraLink services", hr: "CellGuardian i AuraLink usluge" },
    price: { en: "Audit from €99 · field visit €50 deposit", hr: "Audit od 99 € · teren 50 € predujam" },
    body: {
      en: "Mobile security review through CellGuardian, or Wi-Fi and network installation through AuraLink Networks. These are studio services listed on markouzelacuzy.com.",
      hr: "Mobilni sigurnosni pregled putem CellGuardiana ili Wi-Fi i mrežne instalacije putem AuraLink Networksa. To su studijske usluge navedene na markouzelacuzy.com.",
    },
  },
  {
    title: { en: "UZI-G BEATZ™ & AudioToyt", hr: "UZI-G BEATZ™ i AudioToyt" },
    price: { en: "By agreement / custom production", hr: "Po dogovoru / custom produkcija" },
    body: {
      en: "Producer packs, MIDI arrangements, audio-to-video tools and technical support. Store checkout remains locked until official announcement.",
      hr: "Producer packovi, MIDI aranžmani, audio-to-video alati i tehnička podrška. Naplata na storeu ostaje zaključana do službene objave.",
    },
  },
];
