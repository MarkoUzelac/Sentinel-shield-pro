import type { Localized } from "../lib/types";

export type VendorId = "nso" | "paragon" | "intellexa" | "quadream" | "candiru";

export type Vendor = {
  id: VendorId;
  name: string;
  product: string;
  origin: Localized;
  platforms: string[];
  delivery: string[];
  summary: Localized;
  findings: Localized[];
  sources: { label: string; href: string }[];
};

export const vendors: Vendor[] = [
  {
    id: "nso",
    name: "NSO Group",
    product: "Pegasus",
    origin: { en: "Israel", hr: "Izrael" },
    platforms: ["iOS", "Android"],
    delivery: ["One-Click", "Zero-Click"],
    summary: {
      en: "NSO Group markets Pegasus as a government spyware platform for iOS and Android. Public investigations by Citizen Lab, Amnesty International’s Security Lab, and others documented both one-click infection links and later zero-click chains.",
      hr: "NSO Group nudi Pegasus kao vladinu špijunsku platformu za iOS i Android. Javne istrage Citizen Laba, Amnesty International Security Laba i drugih dokumentirale su i infekcijske poveznice s jednim klikom i kasnije lance bez klika.",
    },
    findings: [
      {
        en: "2016 Trident: Citizen Lab and Lookout documented a one-click Safari chain (CVE-2016-4657, CVE-2016-4655, CVE-2016-4656) used against UAE human-rights defender Ahmed Mansoor.",
        hr: "Trident 2016.: Citizen Lab i Lookout dokumentirali su Safari lanac s jednim klikom (CVE-2016-4657, CVE-2016-4655, CVE-2016-4656) korišten protiv branitelja ljudskih prava Ahmeda Mansoora iz UAE-a.",
      },
      {
        en: "2019: WhatsApp disclosed CVE-2019-3568, a zero-click calling vulnerability used to target more than 1,400 phones; WhatsApp later sued NSO Group.",
        hr: "2019.: WhatsApp je objavio CVE-2019-3568, ranjivost poziva bez klika korištenu protiv više od 1.400 telefona; WhatsApp je kasnije tužio NSO Group.",
      },
      {
        en: "2020 KISMET: Citizen Lab reported a suspected iMessage zero-click used against Al Jazeera journalists on iOS 13.",
        hr: "KISMET 2020.: Citizen Lab izvijestio je o sumnjivom iMessage eksploitu bez klika korištenom protiv novinara Al Jazeere na iOS-u 13.",
      },
      {
        en: "2021 FORCEDENTRY (CVE-2021-30860): Citizen Lab captured an iMessage zero-click that abused image/PDF parsing, including a malicious PDF disguised as a GIF, to bypass BlastDoor.",
        hr: "FORCEDENTRY 2021. (CVE-2021-30860): Citizen Lab uhvatio je iMessage eksploataciju bez klika koja je zloupotrijebila parsiranje slika/PDF-a, uključujući zlonamjerni PDF maskiran kao GIF, kako bi zaobišla BlastDoor.",
      },
      {
        en: "2023 BLASTPASS: Citizen Lab found a zero-click PassKit/iMessage chain (CVE-2023-41064, CVE-2023-41061) against fully patched iOS 16.6. Apple and Citizen Lab said Lockdown Mode blocked that attack.",
        hr: "BLASTPASS 2023.: Citizen Lab pronašao je PassKit/iMessage lanac bez klika (CVE-2023-41064, CVE-2023-41061) protiv potpuno ažuriranog iOS-a 16.6. Apple i Citizen Lab naveli su da je Lockdown Mode blokirao taj napad.",
      },
      {
        en: "Amnesty’s 2021 forensic methodology and MVT showed that Pegasus can leave recoverable traces, contrary to claims that it leaves none. Confirmation still requires specialist forensic work.",
        hr: "Amnestyjeva forenzička metodologija iz 2021. i MVT pokazali su da Pegasus može ostaviti tragove koji se mogu povratiti, suprotno tvrdnjama da ne ostavlja tragove. Potvrda i dalje zahtijeva specijalistički forenzički rad.",
      },
    ],
    sources: [
      { label: "Citizen Lab — Million Dollar Dissident / Trident", href: "https://citizenlab.ca/research/million-dollar-dissident-iphone-zero-day-nso-group-uae/" },
      { label: "Citizen Lab — FORCEDENTRY", href: "https://citizenlab.ca/research/forcedentry-nso-group-imessage-zero-click-exploit-captured-in-the-wild/" },
      { label: "Citizen Lab — BLASTPASS", href: "https://citizenlab.ca/blastpass-nso-group-iphone-zero-click-zero-day-exploit-captured-in-the-wild/" },
      { label: "Amnesty — Forensic Methodology Report", href: "https://www.amnesty.org/en/latest/research/2021/07/forensic-methodology-report-how-to-catch-nso-groups-pegasus/" },
    ],
  },
  {
    id: "paragon",
    name: "Paragon Solutions",
    product: "Graphite",
    origin: { en: "Israel", hr: "Izrael" },
    platforms: ["Android", "iOS"],
    delivery: ["Zero-Click"],
    summary: {
      en: "Paragon Solutions, founded in Israel in 2019, sells Graphite. Citizen Lab’s 2025 reporting mapped suspected infrastructure and forensically examined devices after WhatsApp notified targeted users. Meta’s WhatsApp investigation is part of the public record.",
      hr: "Paragon Solutions, osnovan u Izraelu 2019., prodaje Graphite. Izvještaji Citizen Laba iz 2025. mapirali su sumnjivu infrastrukturu i forenzički pregledali uređaje nakon što je WhatsApp obavijestio ciljane korisnike. Istraga WhatsAppa u vlasništvu Mete dio je javnog zapisa.",
    },
    findings: [
      {
        en: "March 2025: Citizen Lab published “Virtue or Vice?”, covering Graphite infrastructure, suspected deployments, and forensic analysis of targeted Android phones in Italy.",
        hr: "Ožujak 2025.: Citizen Lab objavio je “Virtue or Vice?”, s infrastrukturom Graphitea, sumnjivim raspoređivanjima i forenzičkom analizom ciljanih Android telefona u Italiji.",
      },
      {
        en: "WhatsApp said Citizen Lab’s infrastructure work helped it identify and mitigate an active Paragon zero-click. On 31 January 2025 WhatsApp notified about 90 accounts it believed were targeted.",
        hr: "WhatsApp je naveo da je rad Citizen Laba na infrastrukturi pomogao identificirati i ublažiti aktivni Paragonov eksploat bez klika. 31. siječnja 2025. WhatsApp je obavijestio oko 90 računa za koje je vjerovao da su ciljani.",
      },
      {
        en: "Public reporting described a WhatsApp path in which targets were added to a group and a crafted PDF was processed automatically, after which an implant could escape the app sandbox.",
        hr: "Javni izvještaji opisali su WhatsApp put u kojem su mete dodane u grupu i automatski je obrađen pripremljeni PDF, nakon čega je implantat mogao pobjeći iz sandboxa aplikacije.",
      },
      {
        en: "June 2025: Citizen Lab reported the first forensic confirmation of Graphite on iOS, including journalists. Apple threat notifications were part of that public reporting.",
        hr: "Lipanj 2025.: Citizen Lab izvijestio je o prvoj forenzičkoj potvrdi Graphitea na iOS-u, uključujući novinare. Appleove obavijesti o prijetnjama bile su dio tog javnog izvještavanja.",
      },
    ],
    sources: [
      { label: "Citizen Lab — Virtue or Vice? (2025)", href: "https://citizenlab.ca/research/a-first-look-at-paragons-proliferating-spyware-operations/" },
      { label: "Citizen Lab — Graphite Caught (2025)", href: "https://citizenlab.ca/research/first-forensic-confirmation-of-paragons-ios-mercenary-spyware-finds-journalists-targeted/" },
    ],
  },
  {
    id: "intellexa",
    name: "Intellexa Alliance",
    product: "Predator",
    origin: { en: "Founded by Tal Dilian; publicly associated with Cyprus and later Greece", hr: "Osnovao Tal Dilian; javno povezan s Ciprom, kasnije s Grčkom" },
    platforms: ["iOS", "Android"],
    delivery: ["One-Click", "Network Injection"],
    summary: {
      en: "Intellexa is a commercial surveillance alliance founded by Tal Dilian. Cytrox’s Predator spyware is the implant most often named in public research. Google TAG, Citizen Lab, and Amnesty have documented one-click links, network injection, and related products.",
      hr: "Intellexa je savez komercijalnog nadzora koji je osnovao Tal Dilian. Cytroxov Predator najčešće je imenovani implantat u javnim istraživanjima. Google TAG, Citizen Lab i Amnesty dokumentirali su poveznice s jednim klikom, mrežnu injekciju i povezane proizvode.",
    },
    findings: [
      {
        en: "Google TAG assessed that Intellexa packaged multiple Chrome/Android zero-days and sold them to several governments. TAG’s 2024 “Buying Spying” report describes the alliance model.",
        hr: "Google TAG procijenio je da je Intellexa spakirala više Chrome/Android zero-day ranjivosti i prodala ih nekoliko vlada. TAG-ov izvještaj “Buying Spying” iz 2024. opisuje model saveza.",
      },
      {
        en: "2023 Egypt: Citizen Lab and TAG documented SMS/WhatsApp one-click links against Ahmed Eltantawy, plus network injection that redirected HTTP visits to a Predator infection site.",
        hr: "Egipat 2023.: Citizen Lab i TAG dokumentirali su SMS/WhatsApp poveznice s jednim klikom protiv Ahmeda Eltantawyja, plus mrežnu injekciju koja je HTTP posjete preusmjeravala na Predatorovu infekcijsku stranicu.",
      },
      {
        en: "The same campaign used an iOS chain patched as CVE-2023-41991, CVE-2023-41992 and CVE-2023-41993, and an Android Chrome issue CVE-2023-4762.",
        hr: "Ista kampanja koristila je iOS lanac zakrpan kao CVE-2023-41991, CVE-2023-41992 i CVE-2023-41993 te Android Chrome problem CVE-2023-4762.",
      },
      {
        en: "Amnesty’s Predator Files described Mars network injection and Triton, a claimed Samsung baseband infection path that marketing material said used an IMSI catcher to force a 2G downgrade. Those product claims come from leaked sales documents, not from a consumer detection test.",
        hr: "Amnestyjevi Predator Files opisali su Mars mrežnu injekciju i Triton, navodni put infekcije Samsungova basebanda za koji je marketinški materijal tvrdio da koristi IMSI catcher za prisilni pad na 2G. Te tvrdnje o proizvodu dolaze iz procurjelih prodajnih dokumenata, a ne iz potrošačkog testa detekcije.",
      },
    ],
    sources: [
      { label: "Google TAG — Egypt 0-days", href: "https://blog.google/threat-analysis-group/0-days-exploited-by-commercial-surveillance-vendor-in-egypt/" },
      { label: "Citizen Lab — Predator in the wires", href: "https://citizenlab.ca/research/predator-in-the-wires-ahmed-eltantawy-targeted-with-predator-spyware-after-announcing-presidential-ambitions/" },
      { label: "Amnesty — Predator Files technical deep-dive", href: "https://securitylab.amnesty.org/latest/2023/10/technical-deep-dive-into-intellexa-alliance-surveillance-products/" },
      { label: "Google TAG — Buying Spying", href: "https://blog.google/threat-analysis-group/commercial-surveillance-vendors-google-tag-report/" },
    ],
  },
  {
    id: "quadream",
    name: "QuaDream",
    product: "Reign / KingsPawn",
    origin: { en: "Israel", hr: "Izrael" },
    platforms: ["iOS"],
    delivery: ["Zero-Click"],
    summary: {
      en: "QuaDream sold a spyware platform publicly called Reign. In April 2023 Citizen Lab and Microsoft published coordinated research. Microsoft tracked the actor as DEV-0196 and the iOS malware as KingsPawn.",
      hr: "QuaDream je prodavao špijunsku platformu javno zvanu Reign. U travnju 2023. Citizen Lab i Microsoft objavili su usklađeno istraživanje. Microsoft je aktera pratio kao DEV-0196, a iOS zlonamjerni softver kao KingsPawn.",
    },
    findings: [
      {
        en: "Citizen Lab identified at least five civil-society victims in North America, Central Asia, Southeast Asia, Europe and the Middle East.",
        hr: "Citizen Lab identificirao je najmanje pet žrtava iz civilnog društva u Sjevernoj Americi, Srednjoj Aziji, Jugoistočnoj Aziji, Europi i na Bliskom istoku.",
      },
      {
        en: "ENDOFDAYS: Citizen Lab described a suspected iOS 14 zero-click using invisible iCloud calendar invitations, observed on iOS 14.4 and 14.4.2.",
        hr: "ENDOFDAYS: Citizen Lab opisao je sumnjivi iOS 14 eksploat bez klika koji je koristio nevidljive iCloud pozivnice kalendara, uočen na iOS-u 14.4 i 14.4.2.",
      },
      {
        en: "Microsoft assessed with high confidence that KingsPawn was linked to QuaDream, and noted calendar-cleaning behaviour consistent with hiding the invitation trail.",
        hr: "Microsoft je s visokom pouzdanošću procijenio da je KingsPawn povezan s QuaDreamom i uočio ponašanje čišćenja kalendara u skladu sa skrivanjem traga pozivnice.",
      },
      {
        en: "Public reporting placed observed use of the suspected exploit mainly in 2021, overlapping the period when NSO was using FORCEDENTRY.",
        hr: "Javni izvještaji smjestili su uočenu uporabu sumnjivog eksploita uglavnom u 2021., preklapajući se s razdobljem kada je NSO koristio FORCEDENTRY.",
      },
    ],
    sources: [
      { label: "Citizen Lab — Sweet QuaDreams", href: "https://citizenlab.ca/research/spyware-vendor-quadream-exploits-victims-customers/" },
      { label: "Microsoft — DEV-0196 KingsPawn", href: "https://www.microsoft.com/en-us/security/blog/2023/04/11/dev-0196-quadreams-kingspawn-malware-used-to-target-civil-society-in-europe-north-america-the-middle-east-and-southeast-asia/" },
    ],
  },
  {
    id: "candiru",
    name: "Candiru",
    product: "DevilsTongue",
    origin: { en: "Israel", hr: "Izrael" },
    platforms: ["Windows", "Browser"],
    delivery: ["One-Click"],
    summary: {
      en: "Candiru is an Israel-based mercenary spyware vendor. Citizen Lab and Microsoft disclosed its Windows spyware in July 2021. Microsoft tracked the actor as SOURGUM and named the malware DevilsTongue.",
      hr: "Candiru je izraelski dobavljač plaćeničkog špijunskog softvera. Citizen Lab i Microsoft objavili su njegov Windows špijunski softver u srpnju 2021. Microsoft je aktera pratio kao SOURGUM, a zlonamjerni softver nazvao DevilsTongue.",
    },
    findings: [
      {
        en: "Citizen Lab recovered a Windows sample and mapped more than 750 suspected infrastructure domains, many themed as civil-society or media sites.",
        hr: "Citizen Lab povratio je Windows uzorak i mapirao više od 750 sumnjivih infrastrukturnih domena, od kojih su mnoge bile tematski vezane uz civilno društvo ili medije.",
      },
      {
        en: "Microsoft patched two privilege-escalation zero-days used with the malware: CVE-2021-31979 and CVE-2021-33771.",
        hr: "Microsoft je zakrpao dvije zero-day ranjivosti za eskalaciju privilegija korištene uz zlonamjerni softver: CVE-2021-31979 i CVE-2021-33771.",
      },
      {
        en: "Microsoft described browser exploit chains delivered through single-use URLs on messaging apps such as WhatsApp, then Windows privilege escalation.",
        hr: "Microsoft je opisao lance pregledničkih eksploita isporučene jednokratnim URL-ovima u aplikacijama za razmjenu poruka poput WhatsAppa, zatim Windows eskalaciju privilegija.",
      },
      {
        en: "Microsoft reported more than 100 victims, including journalists, human-rights defenders, politicians and dissidents, across several countries.",
        hr: "Microsoft je izvijestio o više od 100 žrtava, uključujući novinare, branitelje ljudskih prava, političare i disidente, u više zemalja.",
      },
    ],
    sources: [
      { label: "Citizen Lab — Hooking Candiru", href: "https://citizenlab.ca/research/hooking-candiru-another-mercenary-spyware-vendor-comes-into-focus/" },
      { label: "Microsoft — DevilsTongue / SOURGUM", href: "https://www.microsoft.com/en-us/security/blog/2021/07/15/protecting-customers-from-a-private-sector-offensive-actor-using-0-day-exploits-and-devilstongue-malware/" },
    ],
  },
];
