# Psykologen Frontend

Angular-frontend för Psykologen-applikationen.

## Förutsättningar

- Node.js 24 LTS (eller 22.22.3+/26+)
- npm 12
- Angular CLI

## Installera dependencies

```bash
npm install
```

## Starta development server

```bash
npm start
```

Alternativt:
```bash
ng serve
```

Applikationen är tillgänglig på `http://localhost:4200/`

## Bygga för produktion

```bash
ng build
```

Build-artefakter hamnar i `dist/` mappen.

## Ikon och installation

Appen går att installera från webbläsaren (*Lägg till på hemskärmen*). Ikonen, en
pratbubbla där Erik skriver, ligger i `public/icons/` som SVG och PNG, och
`public/favicon.ico` är renderad ur samma SVG. `public/manifest.webmanifest` ger namn och
ikoner.

`public/sw.js` är en handskriven service worker som `main.ts` registrerar i
produktionsbygget: nätverk först och cache som reserv, så att appen alltid är färsk med
nät och skalet ändå startar utan. Allt under `/api` går förbi den och cachas aldrig —
samtal, profiler, inloggningen och CSRF-cookien ska alltid komma från backend. Utan nät
startar appen därför på inloggningssidan. Höj cachenamnet i `sw.js` om förcachelistan
ändras.

`Caddyfile` serverar `sw.js` med `Cache-Control: no-cache`, så att en ny version slår
igenom direkt, och manifestet med typen `application/manifest+json`.

## Testa

```bash
ng test
```

## Teknologier

- Angular 22.1
- TypeScript 6.0
- RxJS 7.8
- Karma & Jasmine för testning
