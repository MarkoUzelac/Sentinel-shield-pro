import type { Localized } from "../lib/types";

export type MatrixRow = {
  id: string;
  year: number;
  vendor: string;
  vendorKey: string;
  platform: "Android" | "iOS" | "Cross-platform" | "Windows";
  delivery: "One-Click" | "Zero-Click" | "Network Injection";
  title: Localized;
  summary: Localized;
  sourceLabel: string;
  sourceHref: string;
};

export const matrixRows: MatrixRow[] = [
  {
    id: "trident-2016",
    year: 2016,
    vendor: "NSO Group",
    vendorKey: "nso",
    platform: "iOS",
    delivery: "One-Click",
    title: { en: "Trident one-click Safari chain", hr: "Trident Safari lanac s jednim klikom" },
    summary: {
      en: "Malicious SMS links against Ahmed Mansoor. WebKit RCE plus kernel issues, documented by Citizen Lab and Lookout.",
      hr: "Zlonamjerne SMS poveznice protiv Ahmeda Mansoora. WebKit RCE plus jezgrene ranjivosti, dokumentirali Citizen Lab i Lookout.",
    },
    sourceLabel: "Citizen Lab",
    sourceHref: "https://citizenlab.ca/research/million-dollar-dissident-iphone-zero-day-nso-group-uae/",
  },
  {
    id: "whatsapp-2019",
    year: 2019,
    vendor: "NSO Group",
    vendorKey: "nso",
    platform: "Cross-platform",
    delivery: "Zero-Click",
    title: { en: "WhatsApp calling zero-click", hr: "WhatsApp poziv bez klika" },
    summary: {
      en: "CVE-2019-3568. WhatsApp said the issue was used against more than 1,400 phones and later sued NSO Group.",
      hr: "CVE-2019-3568. WhatsApp je naveo da je problem korišten protiv više od 1.400 telefona i kasnije tužio NSO Group.",
    },
    sourceLabel: "WhatsApp",
    sourceHref: "https://citizenlab.ca/research/forcedentry-nso-group-imessage-zero-click-exploit-captured-in-the-wild/",
  },
  {
    id: "kismet-2020",
    year: 2020,
    vendor: "NSO Group",
    vendorKey: "nso",
    platform: "iOS",
    delivery: "Zero-Click",
    title: { en: "KISMET iMessage zero-click", hr: "KISMET iMessage bez klika" },
    summary: {
      en: "Citizen Lab reported suspected NSO zero-click infections of Al Jazeera journalists on iOS 13.",
      hr: "Citizen Lab izvijestio je o sumnjivim NSO infekcijama bez klika novinara Al Jazeere na iOS-u 13.",
    },
    sourceLabel: "Citizen Lab",
    sourceHref: "https://citizenlab.ca/research/the-great-ipwn-journalists-hacked-with-suspected-nso-group-imessage-zero-click-exploit/",
  },
  {
    id: "forcedentry-2021",
    year: 2021,
    vendor: "NSO Group",
    vendorKey: "nso",
    platform: "iOS",
    delivery: "Zero-Click",
    title: { en: "FORCEDENTRY / CVE-2021-30860", hr: "FORCEDENTRY / CVE-2021-30860" },
    summary: {
      en: "iMessage zero-click abusing image rendering. Citizen Lab captured the exploit in the wild.",
      hr: "iMessage eksploatacija bez klika zlouporabom renderiranja slika. Citizen Lab uhvatio je eksploat u divljini.",
    },
    sourceLabel: "Citizen Lab",
    sourceHref: "https://citizenlab.ca/research/forcedentry-nso-group-imessage-zero-click-exploit-captured-in-the-wild/",
  },
  {
    id: "candiru-2021",
    year: 2021,
    vendor: "Candiru",
    vendorKey: "candiru",
    platform: "Windows",
    delivery: "One-Click",
    title: { en: "DevilsTongue browser and Windows chain", hr: "DevilsTongue preglednički i Windows lanac" },
    summary: {
      en: "Single-use URLs and browser exploits followed by Windows privilege escalation. Citizen Lab and Microsoft.",
      hr: "Jednokratni URL-ovi i preglednički eksploitati, zatim Windows eskalacija privilegija. Citizen Lab i Microsoft.",
    },
    sourceLabel: "Citizen Lab / Microsoft",
    sourceHref: "https://citizenlab.ca/research/hooking-candiru-another-mercenary-spyware-vendor-comes-into-focus/",
  },
  {
    id: "endofdays-2021",
    year: 2021,
    vendor: "QuaDream",
    vendorKey: "quadream",
    platform: "iOS",
    delivery: "Zero-Click",
    title: { en: "ENDOFDAYS iCloud calendar chain", hr: "ENDOFDAYS iCloud lanac kalendara" },
    summary: {
      en: "Suspected zero-click using invisible calendar invitations on iOS 14. Citizen Lab and Microsoft, disclosed 2023.",
      hr: "Sumnjivi eksploat bez klika nevidljivim pozivnicama kalendara na iOS-u 14. Citizen Lab i Microsoft, objavljeno 2023.",
    },
    sourceLabel: "Citizen Lab / Microsoft",
    sourceHref: "https://citizenlab.ca/research/spyware-vendor-quadream-exploits-victims-customers/",
  },
  {
    id: "predator-2021",
    year: 2021,
    vendor: "Intellexa / Cytrox",
    vendorKey: "intellexa",
    platform: "Cross-platform",
    delivery: "One-Click",
    title: { en: "Predator one-click campaigns", hr: "Predator kampanje s jednim klikom" },
    summary: {
      en: "Google TAG reported Cytrox-packaged Chrome/Android zero-days used in multiple countries.",
      hr: "Google TAG izvijestio je o Cytroxovim Chrome/Android zero-day ranjivostima korištenima u više zemalja.",
    },
    sourceLabel: "Google TAG",
    sourceHref: "https://blog.google/threat-analysis-group/protecting-android-users-from-0-day-attacks/",
  },
  {
    id: "egypt-2023",
    year: 2023,
    vendor: "Intellexa / Cytrox",
    vendorKey: "intellexa",
    platform: "Cross-platform",
    delivery: "Network Injection",
    title: { en: "Egypt HTTP network injection", hr: "Egipatska HTTP mrežna injekcija" },
    summary: {
      en: "Citizen Lab and TAG documented on-path injection plus one-click links used to deliver Predator.",
      hr: "Citizen Lab i TAG dokumentirali su injekciju na putu plus poveznice s jednim klikom za isporuku Predatora.",
    },
    sourceLabel: "Citizen Lab / Google TAG",
    sourceHref: "https://citizenlab.ca/research/predator-in-the-wires-ahmed-eltantawy-targeted-with-predator-spyware-after-announcing-presidential-ambitions/",
  },
  {
    id: "blastpass-2023",
    year: 2023,
    vendor: "NSO Group",
    vendorKey: "nso",
    platform: "iOS",
    delivery: "Zero-Click",
    title: { en: "BLASTPASS PassKit zero-click", hr: "BLASTPASS PassKit bez klika" },
    summary: {
      en: "PassKit attachments with malicious images. CVE-2023-41064 and CVE-2023-41061. Lockdown Mode reported to block it.",
      hr: "PassKit privici sa zlonamjernim slikama. CVE-2023-41064 i CVE-2023-41061. Lockdown Mode navodno ga je blokirao.",
    },
    sourceLabel: "Citizen Lab",
    sourceHref: "https://citizenlab.ca/blastpass-nso-group-iphone-zero-click-zero-day-exploit-captured-in-the-wild/",
  },
  {
    id: "triangulation-2023",
    year: 2023,
    vendor: "Kaspersky GReAT (unattributed)",
    vendorKey: "other",
    platform: "iOS",
    delivery: "Zero-Click",
    title: { en: "Operation Triangulation", hr: "Operacija Triangulation" },
    summary: {
      en: "Kaspersky GReAT documented a zero-click iMessage chain using four zero-days, including CVE-2023-41990 and CVE-2023-38606. Public reporting did not assign it to the Israeli vendors in this hub.",
      hr: "Kaspersky GReAT dokumentirao je iMessage lanac bez klika s četiri zero-day ranjivosti, uključujući CVE-2023-41990 i CVE-2023-38606. Javni izvještaji nisu ga pripisali izraelskim dobavljačima iz ovog huba.",
    },
    sourceLabel: "Kaspersky GReAT",
    sourceHref: "https://securelist.com/operation-triangulation-the-last-hardware-mystery/111669/",
  },
  {
    id: "paragon-2025",
    year: 2025,
    vendor: "Paragon Solutions",
    vendorKey: "paragon",
    platform: "Android",
    delivery: "Zero-Click",
    title: { en: "Graphite WhatsApp zero-click", hr: "Graphite WhatsApp bez klika" },
    summary: {
      en: "Citizen Lab and Meta documented a WhatsApp zero-click used to load Graphite, with notifications to about 90 accounts.",
      hr: "Citizen Lab i Meta dokumentirali su WhatsApp eksploataciju bez klika za učitavanje Graphitea, uz obavijesti za oko 90 računa.",
    },
    sourceLabel: "Citizen Lab / Meta",
    sourceHref: "https://citizenlab.ca/research/a-first-look-at-paragons-proliferating-spyware-operations/",
  },
  {
    id: "paragon-ios-2025",
    year: 2025,
    vendor: "Paragon Solutions",
    vendorKey: "paragon",
    platform: "iOS",
    delivery: "Zero-Click",
    title: { en: "First forensic confirmation of Graphite on iOS", hr: "Prva forenzička potvrda Graphitea na iOS-u" },
    summary: {
      en: "Citizen Lab reported forensic confirmation that journalists were targeted with Paragon’s iOS spyware.",
      hr: "Citizen Lab izvijestio je o forenzičkoj potvrdi da su novinari ciljani Paragonovim iOS špijunskim softverom.",
    },
    sourceLabel: "Citizen Lab",
    sourceHref: "https://citizenlab.ca/research/first-forensic-confirmation-of-paragons-ios-mercenary-spyware-finds-journalists-targeted/",
  },
];
