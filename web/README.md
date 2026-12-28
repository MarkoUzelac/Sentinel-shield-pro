# Sentinel Shield PRO · Commercial Spyware Research Hub

Public bilingual (EN/HR) site for **UZIMAFiA. CORP / UZY LABS** by **Marko Uzelac**.

It combines:

- Sentinel Shield PRO product documentation, with a clear statement that findings are heuristic telemetry indicators, not a guaranteed spyware detector
- A research hub on commercial spyware and one-click / zero-click mobile exploits, citing Citizen Lab, Amnesty Tech, Google TAG, Kaspersky GReAT, Microsoft and Meta
- Studio portfolio material adapted from [markouzelacuzy.com](https://markouzelacuzy.com)

## Links

- Studio: https://markouzelacuzy.com
- Contact: kontakt@markouzelacuzy.com
- Sentinel Shield PRO: https://github.com/MarkoUzelac/Sentinel-shield-pro
- Releases: https://github.com/MarkoUzelac/Sentinel-shield-pro/releases
- Public site: https://markouzelac.github.io/Sentinel-shield-pro/
- Download page: https://markouzelac.github.io/Sentinel-shield-pro/download.html

The public download is the verified 1.0.5 debug test APK. Version 1.0.6 is a Google Play candidate and is not offered as a public file.

## Local development

```bash
npm install
npm run dev
```

The dev server listens on `http://127.0.0.1:43123`.

```bash
npm run build
```

Production builds target GitHub Pages at `https://markouzelac.github.io/Sentinel-shield-pro/`. The build writes `404.html` from `index.html` and a `.nojekyll` file so client-side routes resolve under that subpath.
