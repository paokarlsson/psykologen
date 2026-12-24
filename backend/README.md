# Psykologen Backend

Backend för Psykologen-applikationen, i Java 25 utan beroenden utöver JDK:n. Det som annars hade
kommit från Spring och Lombok ligger som vanlig Java-kod i paketet `platform` (se nedan).

## Förutsättningar

- Java 25 (en JDK, eftersom bygget kompilerar)

Inget byggverktyg behövs. `Build.java` körs direkt av `java`, och bygget hämtar ingenting.

## Konfiguration

`backend/.env` (gitignorerad) håller både AI-nyckeln och kontona:

| Variabel | Betydelse |
| --- | --- |
| `ANTHROPIC_API_KEY` / `OPENAI_API_KEY` | API-nyckel för vald leverantör |
| `AI_PROVIDER` | `anthropic` (default) eller `openai` |
| `APP_AUTH_USERS_<n>_USERNAME` | Användarnamn, 3–32 tecken: `a-z`, `0-9`, `-`, `_` |
| `APP_AUTH_USERS_<n>_PASSWORDHASH` | BCrypt-hash, med prefixet `{bcrypt}` |
| `APP_STORAGE_BASE_DIR` | Var användarnas data hamnar (default `data/users`) |
| `COOKIE_SECURE` | `true` när appen ligger bakom HTTPS |
| `TRUSTED_PROXIES` | Valfri. Proxyer vars `X-Forwarded-*` appen litar på, t.ex. `172.30.0.10`. Utan den litar appen på de privata näten, som Spring Boot gjorde |

`.env` läses från katalogen appen startas i. Miljövariabler med samma namn vinner över filen,
och argument (`--AI_PROVIDER=openai`) vinner över båda. Filen läses som en properties-fil:
citattecken runt ett värde blir en del av värdet, och `export` framför en rad fungerar inte.

Skapa en lösenordshash:
```bash
java Build.java run --hash-password=ditt_lösenord
```
Hashar som Spring skrev (`{bcrypt}$2a$10$...`) fungerar som de är.

## Starta backend

```bash
java Build.java run
```
Backend startar på port 8080.

## Köra testerna

```bash
java Build.java
```
Kompilerar appen och kör alla tester med testköraren i `testing`. Testerna täcker bland annat att API:t
kräver inloggning och CSRF-huvudet, att två användare inte kommer åt varandras profil och
trace, att JSON-svaren har de fält frontenden läser, AI-klienterna mot låtsasservrar (också
omförsöken vid 529) och att filer som Spring-versionen skrev går att läsa.

## Bygga för produktion

Dockerfilen kompilerar med `java Build.java compile` och kör appen på modulvägen:
```bash
java --module-path out/main --module psykologen/se.olaslab.psykologen.PsykologenApplication
```

## Struktur

```
Build.java                    bygget: compile, test (standard) och run
src/main/java/module-info.java JDK-modulerna appen använder
src/main/java/se/olaslab/psykologen/
  PsykologenApplication.java  main: konfigurationen och all wiring, i vanlig Java
  auth/                       inloggning, sessioner, CSRF och lösenordshashar
  controller/                 /api/psykologen
  service/, storage/, ...     samtalet, AI-klienterna och filerna
  platform/                   infrastrukturen som appen står på, se nedan
src/test/java/se/olaslab/psykologen/
  AllTests.java               kör alla tester
  testing/                    testköraren: Suite, Runner och Assertions
```

## Infrastrukturen i `platform`

Paketen under `platform` vet ingenting om psykologen, profiler eller promptar. Resten av appen
använder dem, aldrig tvärtom. Varje paket har en beskrivning i sin `package-info.java`.

| Paket | Innehåll | Bygger på |
| --- | --- | --- |
| `util` | loggning och `Lazy` | |
| `config` | konfiguration ur `.env`, miljövariabler och argument | |
| `json` | läsa och skriva JSON | |
| `json.codec` | översätta mellan JSON och Java-typer | `json` |
| `http` | HTTP/1.1-servern | |
| `web` | router, filter, sessioner, cookies och felsvar | `http`, `json`, `json.codec` |
| `client` | HTTP-klient för andra API:er, med omförsök | `json`, `json.codec` |
| `security` | användare, BCrypt och lösenordskontroll | |
| `security.web` | åtkomstregler, inloggning i sessionen och CSRF | `security`, `http`, `web` |

Koden kommer från ramverket Spola 0.2.0, som inte längre finns. Källkoden återskapades ur
jar-filerna i git-historiken, och det som appen inte använder togs bort.
