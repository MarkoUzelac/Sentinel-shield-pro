import type { Localized } from "../lib/types";

export type ObserveLevel = "none" | "limited" | "useful";

export type KillStage = {
  id: string;
  name: Localized;
  what: Localized;
  sentinel: { level: ObserveLevel; text: Localized };
  forensic: { level: ObserveLevel; text: Localized };
  os: { level: ObserveLevel; text: Localized };
};

export const killStages: KillStage[] = [
  {
    id: "delivery",
    name: { en: "Delivery", hr: "Isporuka" },
    what: {
      en: "A lure arrives as a link, message attachment, calendar invite, or a network redirect. Zero-click paths may show the user nothing.",
      hr: "Mamac stiže kao poveznica, privitak poruke, pozivnica kalendara ili mrežno preusmjeravanje. Putovi bez klika korisniku možda ne prikažu ništa.",
    },
    sentinel: {
      level: "limited",
      text: {
        en: "May show unusual DNS, VPN, Wi-Fi or cellular conditions around the time of use. It cannot read message contents or prove that a lure was processed.",
        hr: "Može pokazati neuobičajene DNS, VPN, Wi-Fi ili mobilne uvjete oko vremena korištenja. Ne može čitati sadržaj poruka ni dokazati da je mamac obrađen.",
      },
    },
    forensic: {
      level: "useful",
      text: {
        en: "MVT, backups, crash logs and sysdiagnose can sometimes recover suspicious links, process traces or message artifacts after the fact.",
        hr: "MVT, sigurnosne kopije, crash logovi i sysdiagnose ponekad mogu naknadno povratiti sumnjive poveznice, tragove procesa ili artefakte poruka.",
      },
    },
    os: {
      level: "useful",
      text: {
        en: "Link hygiene, Lockdown Mode, Advanced Protection, and not opening unexpected attachments reduce some one-click paths. Zero-click delivery still depends on parser patches.",
        hr: "Higijena poveznica, Lockdown Mode, Advanced Protection i neotvaranje neočekivanih privitaka smanjuju neke putove s jednim klikom. Isporuka bez klika i dalje ovisi o zakrpama parsera.",
      },
    },
  },
  {
    id: "parsing",
    name: { en: "Parsing / RCE", hr: "Parsiranje / RCE" },
    what: {
      en: "A malformed image, PDF, font, PassKit file or web page triggers memory corruption in a parser or browser engine.",
      hr: "Neispravna slika, PDF, font, PassKit datoteka ili web stranica pokreće oštećenje memorije u parseru ili pregledničkom engineu.",
    },
    sentinel: {
      level: "none",
      text: {
        en: "On-device radio and network telemetry does not observe parser memory corruption or confirm remote code execution.",
        hr: "Telemetrija radija i mreže na uređaju ne promatra oštećenje memorije parsera niti potvrđuje udaljeno izvršavanje koda.",
      },
    },
    forensic: {
      level: "limited",
      text: {
        en: "Crash reports and forensic timelines may show a parser crash or an unusual process, which is a clue rather than a complete exploit reconstruction.",
        hr: "Izvještaji o padovima i forenzičke vremenske crte mogu pokazati pad parsera ili neuobičajen proces, što je trag, a ne potpuna rekonstrukcija eksploita.",
      },
    },
    os: {
      level: "useful",
      text: {
        en: "Timely OS and browser patches, BlastDoor-style isolation, and Lockdown Mode shrink the parser attack surface.",
        hr: "Pravovremene zakrpe OS-a i preglednika, izolacija u stilu BlastDoora i Lockdown Mode smanjuju površinu napada parsera.",
      },
    },
  },
  {
    id: "sandbox",
    name: { en: "Sandbox escape", hr: "Bijeg iz sandboxa" },
    what: {
      en: "Code running in a constrained process tries to reach a more privileged service or another app context.",
      hr: "Kod u ograničenom procesu pokušava dosegnuti privilegiraniju uslugu ili kontekst druge aplikacije.",
    },
    sentinel: {
      level: "none",
      text: {
        en: "A consumer Android telemetry app cannot see sandbox policy decisions or confirm an escape.",
        hr: "Potrošačka Android aplikacija za telemetriju ne vidi odluke sandbox pravila niti može potvrditi bijeg.",
      },
    },
    forensic: {
      level: "limited",
      text: {
        en: "Investigators may later find unexpected processes, files or entitlement use. That work belongs to forensic tooling, not a live radio dashboard.",
        hr: "Istražitelji kasnije mogu pronaći neočekivane procese, datoteke ili korištenje ovlasti. Taj rad pripada forenzičkim alatima, a ne živoj radio nadzornoj ploči.",
      },
    },
    os: {
      level: "useful",
      text: {
        en: "Platform sandboxing, permission prompts and exploit mitigations are the primary controls at this stage.",
        hr: "Sandboxing platforme, upiti za dozvole i ublažavanja eksploita glavne su kontrole u ovoj fazi.",
      },
    },
  },
  {
    id: "privesc",
    name: { en: "Privilege escalation", hr: "Eskalacija privilegija" },
    what: {
      en: "A kernel or system bug is used to gain rights the original process should not have.",
      hr: "Jezgrena ili sustavska greška koristi se za stjecanje prava koja izvorni proces ne bi smio imati.",
    },
    sentinel: {
      level: "none",
      text: {
        en: "Kernel privilege escalation is outside the telemetry Android exposes to ordinary apps.",
        hr: "Eskalacija privilegija jezgre izvan je telemetrije koju Android izlaže običnim aplikacijama.",
      },
    },
    forensic: {
      level: "limited",
      text: {
        en: "Specialist analysis of logs, kernel artifacts or a full filesystem extraction may support a later conclusion.",
        hr: "Specijalistička analiza logova, jezgrenih artefakata ili potpune ekstrakcije datotečnog sustava može podržati kasniji zaključak.",
      },
    },
    os: {
      level: "useful",
      text: {
        en: "Kernel patches, pointer authentication, memory tagging and reboot-based disruption of some implants are OS-level measures.",
        hr: "Zakrpe jezgre, pointer authentication, označavanje memorije i prekid nekih implantata ponovnim pokretanjem mjere su na razini OS-a.",
      },
    },
  },
  {
    id: "persist",
    name: { en: "Persistence / exfiltration", hr: "Postojanost / eksfiltracija" },
    what: {
      en: "The implant collects messages, location, microphone or files and sends them to operator infrastructure. Some implants avoid persistence to reduce detection.",
      hr: "Implantat prikuplja poruke, lokaciju, mikrofon ili datoteke i šalje ih operatorskoj infrastrukturi. Neki implantati izbjegavaju postojanost kako bi smanjili detekciju.",
    },
    sentinel: {
      level: "limited",
      text: {
        en: "Network and DNS inspection, unexpected connections, or radio anomalies can be indicators worth reviewing. They are not proof of spyware exfiltration.",
        hr: "Pregled mreže i DNS-a, neočekivane veze ili radio anomalije mogu biti indikatori vrijedni pregleda. Nisu dokaz eksfiltracije špijunskog softvera.",
      },
    },
    forensic: {
      level: "useful",
      text: {
        en: "MVT and published indicators of compromise are the public forensic path for known campaigns. A quiet MVT run is not a clean bill of health.",
        hr: "MVT i objavljeni indikatori kompromitacije javni su forenzički put za poznate kampanje. Tihi MVT prolaz nije potvrda da je uređaj čist.",
      },
    },
    os: {
      level: "limited",
      text: {
        en: "Account review, OS updates, and Lockdown Mode help. Sophisticated implants may still require professional incident response.",
        hr: "Pregled računa, ažuriranja OS-a i Lockdown Mode pomažu. Sofisticirani implantati i dalje mogu zahtijevati profesionalni odgovor na incident.",
      },
    },
  },
];
