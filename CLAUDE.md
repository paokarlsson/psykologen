# Psykologen

Angular-frontend i `frontend/`, Java-backend i `backend/`. Hur appen körs lokalt och i
produktion står i `README.md`, `backend/README.md` och `DEPLOY.md`.

- Backend byggs och testas med `cd backend && java Build.java` (Java 25, inget byggverktyg).
- Frontend och backend delar origin: inloggningen är en sessionscookie och CSRF-skyddet bygger
  på cookien `XSRF-TOKEN` som Angular skickar tillbaka i `X-XSRF-TOKEN`.

## Infrastrukturen i `platform`

Backend har inga beroenden utöver JDK:n. Det som Spring och Lombok annars hade gett ligger i
`backend/src/main/java/se/olaslab/psykologen/platform/`: HTTP-server, router, sessioner, säkerhet,
JSON, konfiguration, HTTP-klient och loggning. Tabellen i `backend/README.md` visar paketen och
vilka som får bygga på vilka.

- Läs `package-info.java` i paketet innan du ändrar eller lägger till infrastruktur.
- Lägg inte till Spring, Lombok eller andra bibliotek. Saknas något, bygg det minsta som behövs i
  det paket under `platform` där det hör hemma, med tester.
- `platform` får inte importera något ur resten av appen. Affärsregler, och det som bara gäller en
  viss tjänsts API, hör hemma utanför `platform`.
- Inga annoteringar utöver JDK:ns, ingen reflektion för wiring och ingen classpath-scanning.
  Koppla ihop allt i vanlig Java-kod (`PsykologenApplication`).
- Ta bort kod i `platform` som appen slutar använda.
- Testerna använder testköraren i `backend/src/test/java/se/olaslab/psykologen/testing/`. En ny
  testsvit läggs till i `AllTests`.
