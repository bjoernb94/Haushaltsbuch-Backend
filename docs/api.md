# API für die SPA

Vertrag zwischen Backend und SPA: Anmeldung, Endpunkte, Fehlerantworten und Datenformate. Hier steht, was für alle
Endpunkte gilt, dazu Anmeldung, Registrierung, Haushalt einrichten und ändern, Komponenten, Datenexport und Konto löschen. Die Endpunkte der Fachmodule haben je ein eigenes
Dokument:

| Fachmodul  | Komponente                                 | Dokument                                 |
|------------|--------------------------------------------|------------------------------------------|
| Finanzen   | `FINANZUEBERSICHT`                         | [`api/finanzen.md`](api/finanzen.md)     |
| Kategorien | `VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT` | [`api/kategorien.md`](api/kategorien.md) |
| Verträge   | `VERTRAGSUEBERSICHT`                       | [`api/vertraege.md`](api/vertraege.md)   |

Wie man Endpunkte im Backend baut, steht in [Entwicklung](entwicklung.md).

## Endpunkte

Pfade nennen Ressourcen. Aktionen ohne eigene Ressource sind `POST` auf ein Verb unter der Ressource: bisher
`POST /api/finanzen/importe/{id}/lesen` (Lesen starten) und `POST /api/sitzung/verlaengern`. Weitere gibt es nur, wenn
sich kein Substantiv anbietet.

| Endpunkt                          | Zugriff         | Beschreibung                                    |
|-----------------------------------|-----------------|-------------------------------------------------|
| `POST /api/registrierung`         | öffentlich      | Konto in Keycloak und Nutzer anlegen            |
| `POST /api/haushalt`              | angemeldet      | Haushalt einrichten, siehe [Haushalt einrichten](#haushalt-einrichten) |
| `GET /api/haushalt`               | angemeldet      | Haushalt lesen, siehe [Haushalt](#haushalt)     |
| `PUT /api/haushalt/waehrung`      | angemeldet      | Währung des Haushalts ändern, siehe [Haushalt](#haushalt) |
| `PUT /api/haushalt/komponenten`   | angemeldet      | Komponenten des Haushalts ändern, siehe [Haushalt](#haushalt) |
| `GET /api/nutzer/passwortrichtlinie` | öffentlich   | Regeln für Passwörter, siehe [Passwortrichtlinie](#passwortrichtlinie) |
| `GET /api/nutzer/ich`             | angemeldet      | Profil lesen, siehe [Profil](#profil)           |
| `PUT /api/nutzer/ich/sprache`     | angemeldet      | Sprache des Kontos ändern, siehe [Profil](#profil) |
| `PUT /api/nutzer/ich/format`      | angemeldet      | Format des Kontos ändern, siehe [Profil](#profil) |
| `POST /api/nutzer/ich/export`     | angemeldet      | Datenexport anfordern, siehe [Daten exportieren](#daten-exportieren) |
| `GET /api/nutzer/ich/export`      | angemeldet      | Stand des Datenexports, siehe [Daten exportieren](#daten-exportieren) |
| `POST /api/nutzer/ich/loeschung`  | angemeldet      | Konto löschen, siehe [Konto löschen](#konto-löschen) |
| `POST /api/anmeldung`             | öffentlich      | Anmeldung mit E-Mail und Passwort (Session)     |
| `POST /api/abmeldung`             | angemeldet      | Abmeldung, auch bei Keycloak                    |
| `POST /api/sitzung/verlaengern`   | angemeldet      | Sitzung verlängern, siehe [Sitzung](#sitzung)   |
| `GET /api/finanzen/banken`        | `FINANZUEBERSICHT` | Auswahl der Banken, siehe [Finanzen](api/finanzen.md#banken) |
| `POST /api/finanzen/bankkonten`   | `FINANZUEBERSICHT` | Bankkonto anlegen, siehe [Finanzen](api/finanzen.md#bankkonto-anlegen) |
| `GET /api/finanzen/bankkonten`    | `FINANZUEBERSICHT` | Bankkonten nach Bank, siehe [Finanzen](api/finanzen.md#bankkonten-auflisten) |
| `GET /api/finanzen/bankkonten/{id}` | `FINANZUEBERSICHT` | Bankkonto abrufen, siehe [Finanzen](api/finanzen.md#bankkonto-abrufen) |
| `GET /api/finanzen/uebersicht`    | `FINANZUEBERSICHT` | Kennzahlen für Finanzübersicht und Startseite, siehe [Finanzen](api/finanzen.md#kennzahlen) |
| `PUT /api/finanzen/bankkonten/{id}` | `FINANZUEBERSICHT` | Bankkonto ändern, siehe [Finanzen](api/finanzen.md#bankkonto-ändern) |
| `DELETE /api/finanzen/bankkonten/{id}` | `FINANZUEBERSICHT` | Bankkonto löschen, siehe [Finanzen](api/finanzen.md#bankkonto-löschen) |
| `GET /api/finanzen/bankkonten/{bankkontoId}/buchungen` | `FINANZUEBERSICHT` | Buchungen nach Monaten, mit Suche und Filter nach Kategorie, siehe [Finanzen](api/finanzen.md#buchungen-auflisten) |
| `POST /api/finanzen/bankkonten/{bankkontoId}/buchungen` | `FINANZUEBERSICHT` | Buchung erfassen, siehe [Finanzen](api/finanzen.md#buchung-erfassen) |
| `PUT /api/finanzen/bankkonten/{bankkontoId}/buchungen/{id}` | `FINANZUEBERSICHT` | Buchung ändern, siehe [Finanzen](api/finanzen.md#buchung-ändern) |
| `DELETE /api/finanzen/bankkonten/{bankkontoId}/buchungen/{id}` | `FINANZUEBERSICHT` | Buchung löschen, siehe [Finanzen](api/finanzen.md#buchung-löschen) |
| `GET /api/finanzen/bankkonten/{bankkontoId}/buchungen/{id}/loeschvorschau` | `FINANZUEBERSICHT` | Kontostand vor und nach dem Löschen, siehe [Finanzen](api/finanzen.md#buchung-löschen) |
| `PUT /api/finanzen/bankkonten/{bankkontoId}/buchungen/kategorien` | `FINANZUEBERSICHT` | mehrere Buchungen gemeinsam zuordnen, siehe [Finanzen](api/finanzen.md#buchungen-gemeinsam-zuordnen) |
| `POST /api/finanzen/bankkonten/{bankkontoId}/buchungen/kategorien/{zuordnungId}/zuruecknehmen` | `FINANZUEBERSICHT` | gemeinsames Zuordnen rückgängig machen, siehe [Finanzen](api/finanzen.md#gemeinsames-zuordnen-zurücknehmen) |
| `POST /api/finanzen/bankkonten/{bankkontoId}/importe` | `FINANZUEBERSICHT` | Kontoimport anlegen, siehe [Finanzen](api/finanzen.md#import-anlegen) |
| `GET /api/finanzen/bankkonten/{bankkontoId}/importe` | `FINANZUEBERSICHT` | übernommene Importe eines Kontos, siehe [Finanzen](api/finanzen.md#importe-auflisten) |
| `GET /api/finanzen/importe/{id}` | `FINANZUEBERSICHT` | Kontoimport mit Fortschritt abrufen, siehe [Finanzen](api/finanzen.md#import-abrufen) |
| `DELETE /api/finanzen/importe/{id}` | `FINANZUEBERSICHT` | offenen Kontoimport verwerfen oder übernommenen löschen, siehe [Finanzen](api/finanzen.md#import-verwerfen) und [Import löschen](api/finanzen.md#import-löschen) |
| `GET /api/finanzen/importe/{id}/loeschvorschau` | `FINANZUEBERSICHT` | was das Löschen eines übernommenen Imports bewirkt, siehe [Finanzen](api/finanzen.md#import-löschen) |
| `POST /api/finanzen/importe/{id}/dateien` | `FINANZUEBERSICHT` | Kontoauszug-Datei hochladen, siehe [Finanzen](api/finanzen.md#datei-hochladen) |
| `DELETE /api/finanzen/importe/{id}/dateien/{dateiId}` | `FINANZUEBERSICHT` | Datei entfernen, siehe [Finanzen](api/finanzen.md#datei-entfernen) |
| `POST /api/finanzen/importe/{id}/lesen` | `FINANZUEBERSICHT` | Dateien im Hintergrund lesen, siehe [Finanzen](api/finanzen.md#dateien-lesen) |
| `GET /api/finanzen/importe/{id}/vorschau` | `FINANZUEBERSICHT` | was der Import am Konto ändern würde, siehe [Finanzen](api/finanzen.md#import-vorschau) |
| `GET /api/finanzen/importe/{id}/vorschau/dateien/{dateiId}/dubletten` | `FINANZUEBERSICHT` | die einzelnen Dubletten einer Datei, siehe [Finanzen](api/finanzen.md#dubletten-einer-datei) |
| `PUT /api/finanzen/importe/{id}/entscheidungen` | `FINANZUEBERSICHT` | Eingaben der Vorschau speichern, siehe [Finanzen](api/finanzen.md#entscheidungen-speichern) |
| `POST /api/finanzen/importe/{id}/uebernahme` | `FINANZUEBERSICHT` | Import übernehmen: Buchungen und Salden speichern, siehe [Finanzen](api/finanzen.md#import-übernehmen) |
| `GET /api/kategorien`             | `VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT` | Kategorienkatalog des Haushalts, siehe [Kategorien](api/kategorien.md#kategorien-abrufen) |
| `POST /api/kategorien`            | `VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT` | Kategorie anlegen, siehe [Kategorien](api/kategorien.md#kategorie-anlegen) |
| `PUT /api/kategorien/{id}`        | `VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT` | Kategorie ändern und ausblenden, siehe [Kategorien](api/kategorien.md#kategorie-ändern) |
| `DELETE /api/kategorien/{id}`     | `VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT` | Kategorie löschen, benutzte mit Ersatz, siehe [Kategorien](api/kategorien.md#kategorie-löschen) |
| `POST /api/vertraege`             | `VERTRAGSUEBERSICHT` | Vertrag anlegen, siehe [Verträge](api/vertraege.md#vertrag-anlegen)    |
| `GET /api/vertraege`              | `VERTRAGSUEBERSICHT` | Verträge auflisten, siehe [Verträge](api/vertraege.md#verträge-auflisten) |
| `GET /api/vertraege/{id}`         | `VERTRAGSUEBERSICHT` | Vertrag abrufen, siehe [Verträge](api/vertraege.md#vertrag-abrufen)    |
| `PUT /api/vertraege/{id}`         | `VERTRAGSUEBERSICHT` | Vertrag ändern, siehe [Verträge](api/vertraege.md#vertrag-ändern)     |
| `DELETE /api/vertraege/{id}`      | `VERTRAGSUEBERSICHT` | Vertrag löschen, siehe [Verträge](api/vertraege.md#vertrag-löschen)    |
| `POST /api/vertraege/{id}/wiederaufnahme` | `VERTRAGSUEBERSICHT` | Gekündigten Vertrag wieder aufnehmen, siehe [Wieder aufnehmen](api/vertraege.md#wieder-aufnehmen) |
| `GET /api/vertraege/uebersicht`   | `VERTRAGSUEBERSICHT` | Kennzahlen, siehe [Verträge](api/vertraege.md#übersicht-der-verträge)         |
| `POST /api/vertraege/vorschau`    | `VERTRAGSUEBERSICHT` | Werte fürs Formular berechnen, siehe [Vorschau](api/vertraege.md#vorschau) |
| `/actuator/health`                | öffentlich      | Health Check, inkl. Probes `liveness`/`readiness`|
| `/actuator/health/systemstatus`   | öffentlich      | Status für die Login-Seite: `db`, `keycloak`     |
| `/actuator/health/wechselkurse`   | öffentlich      | Stand der Wechselkurse, siehe [Wechselkurse](#wechselkurse) |
| `GET /actuator/info`              | öffentlich      | Version und Umgebung, siehe [Version und Umgebung](#version-und-umgebung) |

Die vollständige API-Beschreibung (OpenAPI 3.1) liegt als [`openapi.json`](openapi.json) im Repo,
z.&nbsp;B. um daraus Typen und Feldregeln für die SPA zu erzeugen (siehe [Feldregeln](#feldregeln)); sie wird bei
jedem Build neu erzeugt. Antworten
enthalten immer alle Felder, was fehlt, ist `null`. Zur Laufzeit
zeigt sie die Swagger UI (`/swagger-ui.html`, nur dev). Je Endpunkt und Fehlerstatus nennt sie alle möglichen
Fehlercodes, auch als `enum` von `code` (siehe [Fehlerantworten](#fehlerantworten)). Abläufe, die Bedeutung der
Fehlercodes und Datenformate stehen nur hier und in den Dokumenten der Fachmodule.

### Systemstatus

Für die Login-Seite: `GET /actuator/health/systemstatus` liefert nur `UP`/`DOWN` je Komponente,
ohne Details; ist eine Komponente `DOWN`, antwortet der Endpunkt mit 503:

```json
{ "status": "UP", "components": { "db": { "status": "UP" }, "keycloak": { "status": "UP" } } }
```

Wie die Prüfung von `keycloak` arbeitet und was für Container-Healthchecks gilt, steht unter
[Betrieb](betrieb.md#systemstatus).

### Wechselkurse

Für die Einstellungen: `GET /actuator/health/wechselkurse` meldet, wie aktuell die Wechselkurse der EZB sind, mit
der einen Komponente `ezb`. Das Backend lädt die Kurse erst, wenn eine Umrechnung sie braucht
([ADR 0031](entscheidungen/0031-wechselkurse-nur-im-cache.md)), und fragt für diesen Endpunkt nicht selbst bei der
EZB an.

| `status`  | HTTP | Bedeutung                                                                         |
|-----------|------|-----------------------------------------------------------------------------------|
| `UNKNOWN` | 200  | Seit dem Start des Backends wurden noch keine Kurse gebraucht                     |
| `UP`      | 200  | Der letzte Abruf hat geklappt                                                     |
| `DOWN`    | 503  | Der letzte Abruf ist gescheitert; vorhandene Kurse werden weiter genutzt, Summen können unvollständig sein |

Details, soweit bekannt: `letzterErfolg` und `letzterFehler` (Zeitstempel in UTC) und `neuesterKurs` (Tag des
neuesten geladenen Kurses, vor 16 Uhr meist der Vortag):

```json
{ "status": "UP", "components": { "ezb": { "status": "UP",
  "details": { "letzterErfolg": "2026-12-11T15:05:12Z", "neuesterKurs": "2026-12-11" } } } }
```

### Version und Umgebung

`GET /actuator/info` nennt Version und Build-Zeit des Backends, den Commit und die Umgebung
(`stage`: `DEV` oder `PROD`). Der Endpunkt steht nicht in `openapi.json`, der Typ in der SPA ist
von Hand geschrieben. `git` ist leer (`{}`), wenn das Backend ohne `.git` gebaut wurde.

```json
{
  "build": { "version": "0.1.0", "time": "2026-11-05T17:00:00Z" },
  "git": { "commit": { "id": "48eaea5" } },
  "app": { "stage": "DEV" }
}
```

## Anmeldung und Zugriffsschutz

Angemeldet wird nur per Session: Die SPA hat ein eigenes Login-Formular und schickt E-Mail und
Passwort an `POST /api/anmeldung`. Das Backend holt damit die Tokens direkt bei Keycloak (Password
Grant, in Keycloak *Direct access grants*) und legt die Session an; die SPA erhält nur das
Session-Cookie `SESSION` (`HttpOnly`, `SameSite=Lax`, in prod `Secure`). Die Session übersteht Neustarts und Updates des Backends. Es gibt keine Weiterleitung zu Keycloak. Bearer-Tokens nimmt das Backend nicht an
([Entscheidung 0009](entscheidungen/0009-nur-session-anmeldung.md)); eine Anfrage nur mit
`Authorization: Bearer …` gilt als nicht angemeldet.

### Ablauf für die SPA

- **CSRF:** Das Backend setzt das Cookie `XSRF-TOKEN` (bei jeder Antwort, auch bei 401; `Secure` wie `SESSION`). Jede
  schreibende Anfrage, auch Anmeldung und Registrierung, schickt den Wert im Header
  `X-XSRF-TOKEN` zurück. Nach der Anmeldung wird das Token erneuert; Angular liest es dafür
  ohnehin vor jeder Anfrage neu aus dem Cookie.
- **Beim Start** (und nach Anmeldung oder Registrierung): `GET /api/nutzer/ich`. **401** → Login-Seite zeigen,
  **200** → angemeldet, Sprache und Format aus dem [Profil](#profil) übernehmen, danach `GET /api/haushalt`: **404** `KEIN_HAUSHALT` → noch ohne Haushalt, Schritt 2 der
  Registrierung zeigen ([Haushalt einrichten](#haushalt-einrichten)), **200** → Bereiche nach `komponenten`
  einblenden.
- **Anmeldung:** `POST /api/anmeldung` mit `{"email": "...", "passwort": "..."}`.
  - **204**: angemeldet, Session-Cookie gesetzt
  - **401**, `code` `ANMELDUNG_UNGUELTIG`: E-Mail-Adresse oder Passwort falsch
  - **403**, `code` `ANMELDUNG_GESPERRT`: Konto deaktiviert oder nach Fehlversuchen vorübergehend gesperrt
  - **403**, `code` `ANMELDUNG_NICHT_EINGERICHTET`: in Keycloak stehen Pflichtschritte aus
  - **403**, `code` `KONTO_UNVOLLSTAENDIG`: Passwort stimmt, aber zum Konto gibt es im Backend keinen
    Nutzer (z.&nbsp;B. nach einem Fehler bei der Registrierung oder einem direkt in Keycloak angelegten Konto).
    Erneutes Anmelden hilft nicht, nur der Support ([Betrieb](betrieb.md#konten-und-registrierung)); die SPA verweist
    darauf. Ein Nutzer ohne Haushalt wird dagegen angemeldet.
  - **400**, `code` `VALIDIERUNG`: Felder fehlen oder sind leer
  - **503**, `code` `KEYCLOAK_NICHT_ERREICHBAR`: Keycloak antwortet nicht rechtzeitig (Token-Endpunkt oder Admin API)
- **Registrierung:** Nach **201** ist der Nutzer direkt angemeldet, hat aber noch keinen Haushalt; die SPA zeigt
  Schritt 2 ([Haushalt einrichten](#haushalt-einrichten)). Scheitert nur die automatische Anmeldung, bleibt es bei
  201 und die SPA zeigt die Login-Seite (erkennbar an der 401 beim nächsten Aufruf).
- **Abmeldung:** `POST /api/abmeldung` → **204**. Beendet die Session im Backend und die Sitzung
  bei Keycloak. Ist Keycloak nicht erreichbar, endet nur die Session im Backend (trotzdem 204); die
  Sitzung bei Keycloak läuft dann von selbst ab.

Die SPA muss das Backend über denselben Origin erreichen, lokal über den Angular-Dev-Proxy
(`/api` auf `http://localhost:8080`). Nur dann schickt der Browser Session- und XSRF-Cookie mit;
CORS ist im Backend nicht konfiguriert.

### Sitzung

Die Session im Backend speichert das Refresh Token von Keycloak. Läuft das Access Token ab
(Standard 5 Minuten), erneuert das Backend die Sitzung beim nächsten Request bei Keycloak.
Lehnt Keycloak das ab (Sitzung abgelaufen oder in Keycloak beendet, Konto deaktiviert), wird
die Session beendet und der Request erhält 401. Ein in Keycloak gesperrter Nutzer ist also
spätestens nach Ablauf des Access Tokens abgemeldet. Ist Keycloak nicht erreichbar, bleibt die
Session bestehen und die Erneuerung wird beim nächsten Request wiederholt; der Request wartet dabei
höchstens den Timeout (siehe [Betrieb](betrieb.md#konfiguration)).

Wie lange eine Anmeldung ohne Aktivität hält, bestimmt das Kürzere aus Session-Timeout des
Backends (Standard 30 Minuten) und *SSO Session Idle* im Realm (Standard 30 Minuten). Jeder Request auf `/api/**`
mit Session-Cookie zählt als Aktivität: Der Session-Timeout beginnt neu, *SSO Session Idle* mit der nächsten
Erneuerung, also spätestens nach Ablauf des Access Tokens. Die SPA darf deshalb keine `/api/**`-Abfragen ohne Zutun des
Nutzers machen (z.&nbsp;B. regelmäßiges Nachladen), sie hielten die Sitzung offen. `/actuator/**` liest die Session nicht
und verlängert nichts, auch wenn der Browser das Cookie mitschickt (z.&nbsp;B. beim Systemstatus, den die SPA
regelmäßig abfragt). Unabhängig von Aktivität endet jede Sitzung nach *SSO Session Max* (Standard 10 Stunden);
danach meldet man sich neu an.

**Restzeit:** Jede Antwort unter `/api/**` trägt bei bestehender Session zwei Header, in ganzen Sekunden ab der
Antwort (keine Zeitpunkte, die Uhr des Browsers kann falsch gehen):

| Header             | Bedeutung                                                                                   |
|--------------------|---------------------------------------------------------------------------------------------|
| `Sitzung-Rest`     | bis zum Ablauf wegen Inaktivität; beginnt mit Requests und `POST /api/sitzung/verlaengern` neu |
| `Sitzung-Max-Rest` | bis zum festen Ende (*SSO Session Max*); lässt sich bewusst nicht verlängern               |

Das gilt auch für Fehlerantworten und für die Antwort der Anmeldung bzw. Registrierung. Ohne Session (nicht
angemeldet, abgemeldet, eben abgelaufen) fehlen beide. Ist `Sitzung-Rest` kleiner als `Sitzung-Max-Rest`, hilft
Verlängern; sonst endet die Sitzung in jedem Fall nach `Sitzung-Max-Rest`. Einen Endpunkt nur zum Abfragen gibt es
bewusst nicht: Er würde die Sitzung selbst verlängern ([Entscheidung 0029](entscheidungen/0029-restzeit-der-sitzung-als-header.md)).
Mehrere Tabs stimmen sich im Browser ab.

**Verlängern:** `POST /api/sitzung/verlaengern` (ohne Body, mit CSRF-Token) erneuert die Tokens sofort bei Keycloak,
auch wenn das Access Token noch gilt, sodass Session-Timeout und *SSO Session Idle* neu beginnen.

- **204**: verlängert, die neue Restzeit steht in den Headern
- **401** `NICHT_ANGEMELDET`: keine Session, oder die Sitzung besteht bei Keycloak nicht mehr (die Session ist dann
  beendet)
- **503** `KEYCLOAK_NICHT_ERREICHBAR`: nicht verlängert, die Session bleibt; beim nächsten Versuch erneut

### Antworten und öffentliche Endpunkte

Antworten unter `/api/**`: **401** ohne Anmeldung (`NICHT_ANGEMELDET`), **403** bei fehlender
Berechtigung (`KEIN_ZUGRIFF`) oder fehlendem CSRF-Token (`CSRF_TOKEN_UNGUELTIG`); zum Format siehe
[Fehlerantworten](#fehlerantworten).

Öffentlich ohne Anmeldung sind nur `/actuator/health/**`, `/actuator/info`,
`POST /api/registrierung`, `POST /api/anmeldung`, `GET /api/nutzer/passwortrichtlinie` und im dev-Profil die OpenAPI-Dokumentation.

## Komponenten

Beim [Einrichten des Haushalts](#haushalt-einrichten) wählt der Nutzer Komponenten; sie entscheiden, welche Fachmodule er
nutzen darf. Die Komponenten gehören seinem Haushalt und liegen in unserer Datenbank
(`haushalt_komponente`), nicht als Rollen in Keycloak. Änderungen greifen so sofort und nicht erst nach einem neuen Login.

| Komponente             | Modul        | API-Pfad              |
|------------------------|--------------|-----------------------|
| `FINANZUEBERSICHT`     | `finanzen`   | `/api/finanzen/**`    |
| `VERTRAGSUEBERSICHT`   | `vertraege`  | `/api/vertraege/**`   |
| `VERSORGUNGSVERTRAEGE` | `versorgung` | `/api/versorgung/**`  |
| `PORTFOLIO`            | `portfolio`  | `/api/portfolio/**`   |

Den Kategorienkatalog (Modul `kategorien`, `/api/kategorien/**`) nutzen Verträge und Buchungen; er ist mit einer der
beiden Komponenten `VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT` erreichbar.

Welcher Begriff zu welcher Komponente gehört (z.&nbsp;B. Finanzübersicht und Modul `finanzen`), steht im
[Glossar](glossar.md).

Das Backend prüft bei jeder Anfrage auf einen dieser Pfade, ob der Haushalt des Nutzers die
Komponente (beim Kategorienkatalog: eine der beiden) gebucht hat, sonst **403** `KEIN_ZUGRIFF`, auch solange der Nutzer noch keinen Haushalt hat.

Die SPA liest die gebuchten Komponenten mit dem [Haushalt](#haushalt) (`GET /api/haushalt`) und blendet danach
Bereiche ein oder aus. Das ist reine Anzeige, der Schutz liegt im Backend. Ändern lassen sie sich mit
`PUT /api/haushalt/komponenten` ([Haushalt](#haushalt)); die Änderung gilt sofort, auch für die Zugriffsprüfung. Wird
eine Komponente ausgeschaltet, **bleiben ihre Daten erhalten**, nur der Zugriff ist gesperrt; nach dem Einschalten sind
sie wieder da.

## Fehlerantworten

Alle Fehler kommen als `ProblemDetail` (RFC 9457, `Content-Type: application/problem+json`). Die
SPA erkennt den Fehler an `code` und zeigt den Text selbst in der Sprache des Nutzers an; `detail`
ist englisch und nur für Entwickler und Logs gedacht.

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request contains invalid fields.",
  "instance": "/api/registrierung",
  "code": "VALIDIERUNG",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "felder": [
    { "feld": "vorname", "code": "Size", "parameter": { "max": 255 } },
    { "feld": "email", "code": "Email", "parameter": { "regexp": "^(?=[^@]{1,64}@)…$" } }
  ]
}
```

`traceId` (32 Hex-Zeichen, W3C Trace Context) steht in jeder Fehlerantwort und in jeder Logzeile derselben Anfrage
([Entscheidung 0054](entscheidungen/0054-trace-id-nach-w3c-trace-context.md)). Die SPA zeigt sie bei
`INTERNER_FEHLER`, damit der Nutzer sie dem Betreiber nennen kann; sie fehlt, wenn das Tracing aus ist.

Bei `VALIDIERUNG` listet `felder` jeden Verstoß einzeln (ein Feld kann mehrere haben): `code` ist
der Name der Bean-Validation-Annotation (`NotNull`, `NotEmpty`, `Size`, `Email` …), `parameter`
enthält deren gesetzte Attribute (z.&nbsp;B. `min`, `max`), bei eigenen Regeln alle (z.&nbsp;B. `von` und `bis` bei
`PlausiblesDatum`). Dieselben Regeln mit denselben `parameter`n stehen je Feld in der OpenAPI, siehe
[Feldregeln](#feldregeln).

- **Fachliche Prüfungen** (z.&nbsp;B. unbekannte oder fremde Kategorie) kommen im selben Format,
  `code` ist ebenfalls ein Name in PascalCase, z.&nbsp;B.
  `{ "feld": "kategorieId", "code": "Unbekannt", "parameter": {} }`. Diese Codes stehen beim Endpunkt.
- **Regeln über mehrere Felder** (z.&nbsp;B. Laufzeitende nach Beginn) hängen am Feld, das die SPA
  markieren soll; `code` ist der Name der Regel, z.&nbsp;B. `LaufzeitendeNachBeginn`. Sie gelten bei jedem Speichern,
  auch wenn die Änderung den Verstoß nicht selbst verursacht hat (z.&nbsp;B. ältere Daten), und kommen alle auf einmal,
  aber erst, wenn jedes Feld für sich gültig ist: Eine Antwort enthält also entweder Fehler einzelner Felder oder
  solche über mehrere. In Listen ist `feld` ein Pfad mit der Position in der Anfrage, z.&nbsp;B. `preise[2].gueltigAb`;
  ohne passendes Feld ist `feld` `null`. `parameter` enthält, was die SPA für ihren Text braucht (z.&nbsp;B. den
  Beginn, wenn ein Preis davor liegt); welche, steht beim Endpunkt.

**Ein Code, eine Bedeutung:** Die SPA hat je `code` einen Text für alle Formulare (ADR
[0025](entscheidungen/0025-validierung-in-der-spa.md)). Derselbe Code bedeutet daher überall dieselbe Regel und hat
dieselben `parameter`, auch in anderen Modulen (`ErlaubteWaehrung` bei Verträgen wie später bei Konten); er ist
nicht je Modul eindeutig, sondern je Bedeutung. Eine Regel mit anderer Bedeutung bekommt einen eigenen Namen. Ein
Formular überschreibt den Text für ein Feld nur, um ihn genauer zu machen, nicht weil der Code dort etwas anderes
meint.

| `code`                 | Status | Bedeutung                                                     |
|------------------------|--------|---------------------------------------------------------------|
| `VALIDIERUNG`          | 400    | Ungültige Felder im Request-Body, siehe `felder`; vereinzelt auch ein Parameter wie `ersatzId` beim [Löschen einer Kategorie](api/kategorien.md#kategorie-löschen) |
| `ANFRAGE_UNGUELTIG`    | 400    | Request nicht lesbar (kaputtes JSON, falscher JSON-Typ, unbekanntes Feld oder Enum-Wert …), siehe [Was die API annimmt](#was-die-api-annimmt) |
| `NICHT_ANGEMELDET`     | 401    | Keine oder abgelaufene Anmeldung                              |
| `KEIN_ZUGRIFF`         | 403    | Keine Berechtigung, z.&nbsp;B. Komponente nicht gebucht       |
| `CSRF_TOKEN_UNGUELTIG` | 403    | CSRF-Token fehlt oder ist ungültig                            |
| `NICHT_GEFUNDEN`       | 404    | Unbekannter Pfad oder Datensatz, auch eines fremden Haushalts |
| `KEIN_HAUSHALT`        | 404    | Noch kein Haushalt eingerichtet (Schritt 2 der Registrierung), siehe [Haushalt einrichten](#haushalt-einrichten) |
| `METHODE_NICHT_ERLAUBT`| 405    | HTTP-Methode nicht unterstützt                                |
| `DATEI_ZU_GROSS`       | 413    | Hochgeladene Datei größer als erlaubt (beim Kontoimport 10&nbsp;MB), siehe [Kontoimport](api/finanzen.md#datei-hochladen) |
| `KONFLIKT`             | 409    | Daten wurden inzwischen geändert (veraltete `version`) oder gleichzeitig angelegt |
| `WIRD_VERWENDET`       | 409    | Löschen abgelehnt, weil anderes noch darauf verweist ([ADR 0024](entscheidungen/0024-validierung.md)), z.&nbsp;B. eine benutzte [Kategorie](api/kategorien.md#kategorie-löschen) ohne Ersatz |
| `INTERNER_FEHLER`      | 500    | Unerwarteter Fehler; Details nur im Log                       |
| `KEYCLOAK_NICHT_ERREICHBAR` | 503 | Keycloak antwortet nicht rechtzeitig (Anmeldung, Registrierung, Sitzung verlängern, Bankkonten anderer Mitglieder) |

Welche Codes ein Endpunkt je Status liefern kann, steht in [`openapi.json`](openapi.json) an der Antwort: in der
Beschreibung und als `enum` von `code` (z.&nbsp;B. 403 bei der Anmeldung: `ANMELDUNG_GESPERRT`,
`ANMELDUNG_NICHT_EINGERICHTET`, `CSRF_TOKEN_UNGUELTIG`, `KONTO_UNVOLLSTAENDIG`). Mit erzeugten Typen kann die SPA so
gezielt prüfen. `INTERNER_FEHLER` (500) steht an jedem Endpunkt; `METHODE_NICHT_ERLAUBT` und `NICHT_GEFUNDEN` für
unbekannte Pfade gehören zu keinem Endpunkt und stehen nur hier.

Dazu kommen die Codes der einzelnen Endpunkte: bei der [Anmeldung](#ablauf-für-die-spa),
[Registrierung](#registrierung), beim [Einrichten des Haushalts](#haushalt-einrichten), beim
[Datenexport](#daten-exportieren) und beim [Löschen des Kontos](#konto-löschen) hier, die der Fachmodule in einer Tabelle „Fehlercodes“ am Anfang ihres Dokuments
(z.&nbsp;B. [Verträge](api/vertraege.md#fehlercodes)).

## Feldregeln

Jede Regel an einem einzelnen Feld einer Anfrage steht in [`openapi.json`](openapi.json) am Feld, damit die SPA sie
vor dem Absenden prüfen kann, ohne sie nachzubauen
([ADR 0025](entscheidungen/0025-validierung-in-der-spa.md)). Regeln über mehrere Felder stehen dort nicht, sie
meldet nur das Backend (Vorschau oder Speichern).

- **`x-regeln`:** alle Regeln des Felds als Liste aus `code` und `parameter`, genau wie sie im Feldfehler stünden.
  Die SPA braucht je `code` eine Prüfung und einen Text, für Vorabprüfung und Fehler des Backends dieselben. Regeln an
  den Einträgen einer Liste (z.&nbsp;B. `NotNull` an jedem Preis) stehen an `items`.
  ```json
  "gueltigAb": {
    "type": "string", "format": "date", "pattern": "^[0-9]{4}-[0-9]{2}-[0-9]{2}$",
    "x-regeln": [
      { "code": "Datum", "parameter": { "muster": "^[0-9]{4}-[0-9]{2}-[0-9]{2}$" } },
      { "code": "NotNull", "parameter": {} },
      { "code": "PlausiblesDatum", "parameter": { "bis": "2199-12-31", "von": "1900-01-01" } }
    ]
  }
  ```
- **Standardangaben von JSON Schema** stehen zusätzlich, wo sie die Regel ausdrücken können: `required`,
  `maxLength`/`minLength`, `maxItems`/`minItems`, `minimum`/`maximum`/`exclusiveMinimum`, `format: email` und
  `pattern`, Enums als `enum`. Ein `minLength`/`minItems` von 0 fehlt, es sagt nichts. Maßgeblich ist `x-regeln`;
  eigene Regeln wie `PlausiblesDatum`, `ErlaubteWaehrung`, `ErlaubteSprache` und `Digits` stehen nur dort. Das
  `pattern` von `Datum` und `Dezimalzahl` steht an beiden Stellen. Jedes Feld
  in `required` hat dort auch `NotNull` oder `NotEmpty`.
- **E-Mail-Adressen** prüft das Backend mit einem Muster, das als `pattern` und als `parameter.regexp` der Regel
  `Email` dasteht. Es bedeutet in JavaScript dasselbe (`RegExp` mit `u`- oder `v`-Flag, wie im HTML-Attribut
  `pattern`): nur ASCII, Domain mit Endung (`a@localhost` gilt nicht), vor dem `@` höchstens 64 Zeichen. Die SPA
  übernimmt es, statt die Regel von Hibernate nachzubauen.
- **`x-bereinigt: true`:** Text, den das Backend vor der Prüfung bereinigt, siehe [Texte](#texte). Bei Listen von
  Texten steht es an `items`.
- **`x-unbereinigt: true`:** Text, den das Backend nicht bereinigt (Passwort), siehe [Texte](#texte).

`OpenApiExportTests` prüft, dass jede Feldregel jeder Anfrage so beschrieben ist.

## Was die API annimmt

Das Backend liest Request-Bodys streng: Jeder Wert muss den JSON-Typ haben, den die OpenAPI für sein Feld angibt.
Umgewandelt wird nichts, damit ein Fehler im Client nicht als anderer Wert gespeichert wird
([ADR 0038](entscheidungen/0038-datum-als-string-und-strenges-lesen.md)). Die Grenze:

- **Falscher JSON-Typ oder unbekanntes Feld:** **400** `ANFRAGE_UNGUELTIG`, ohne `felder`. Das sind:
  - ein Feld, das die OpenAPI für die Anfrage nicht nennt (`"zahlwiese"`), auch eines aus der Antwort (`id`),
  - ein String für eine Zahl oder einen Wahrheitswert (`"1"`, `"true"`) und eine Zahl für einen Wahrheitswert (`1`),
  - eine Kommazahl für eine Ganzzahl (`1.0`),
  - ein unbekannter Enum-Wert, auch in anderer Schreibweise (`"monatlich"`), und eine Zahl für ein Enum (`0`),
  - ein leerer String für alles, was kein Text ist (Zahl, Wahrheitswert, Enum, Liste, Objekt),
  - ein einzelner Wert statt einer Liste,
  - eine Zahl oder ein Wahrheitswert für einen Text, ein Datum oder einen Dezimalwert (`12.5`, `20261217`).
- **Richtiger JSON-Typ, ungültiger Wert:** **400** `VALIDIERUNG` mit dem Feldfehler, zusammen mit allen übrigen,
  siehe [Fehlerantworten](#fehlerantworten). Dazu gehören ein Datum in anderer Form (`Datum`, siehe
  [Geldbeträge und Datum](#geldbeträge-und-datum)), ein Dezimalwert in anderer Form (`Dezimalzahl`) und Werte, die
  als String mit eigener Regel kommen (`ErlaubteWaehrung`, `ErlaubteSprache`, `ErlaubtesFormat`).

Texte bereinigt das Backend vor der Prüfung (siehe [Texte](#texte)); ein leerer Text ist also `null`, kein Fehler.

## Texte

Das Backend bereinigt alle Texte in Anfragen, bevor es sie prüft: Leerraum am Anfang und Ende fällt weg, leere
Texte werden `null`. Ein Pflichttext aus Leerzeichen gilt damit als fehlend (Feldfehler `NotNull`), und
Höchstlängen zählen den bereinigten Text. Nur das Passwort bleibt, wie es ist; ein leeres ergibt `NotEmpty`.

Welche Felder bereinigte Texte sind, steht in der OpenAPI als `x-bereinigt` an jedem solchen Feld einer Anfrage
(auch an E-Mail-Adressen mit `format: email`). Die SPA prüft diese Felder ebenso bereinigt: `required` bzw. `NotNull`
heißt dort „nicht leer und nicht nur Leerzeichen“, auch wenn die OpenAPI dafür kein `minLength` angibt, und
`maxLength` gilt für den getrimmten Text. Felder mit `x-unbereinigt` prüft sie, wie sie eingegeben sind. Andere
`string`-Felder sind keine Texte in diesem Sinn und werden nicht bereinigt, z.&nbsp;B. Enums, Datum, Dezimalwerte
und IDs; aus dem
Fehlen eines `format` lässt sich das nicht ablesen. Die Währung in Anfragen (`waehrung`) ist bereinigt, obwohl sie auf
das Schema `Waehrung` verweist (siehe [Geldbeträge](#geldbeträge-und-datum)), ebenso `sprache` und `format` (Schemas
`Sprache` und `Format`, siehe [Profil](#profil)). In Antworten steht `x-bereinigt` nicht.

## Geldbeträge und Datum

**Dezimalwerte** (Beträge, Prozente, Anteile) sind in Anfragen und Antworten **Dezimal-Strings**, keine JSON-Zahlen,
damit kein Client sie als Gleitkommazahl liest ([ADR 0037](entscheidungen/0037-dezimalwerte-als-string.md)):
`"1234.50"` statt `1234.5`. Kanonische Form: Punkt als Dezimaltrenner, keine Tausendertrennzeichen, kein Exponent,
optional `-`, also das Muster `^-?[0-9]+(\.[0-9]+)?$`; es steht in der OpenAPI als `pattern` an jedem Dezimalfeld und
in Anfragen als Feldregel `Dezimalzahl` in `x-regeln`. Ganzzahlen (`version`, `kuendigungsfristMonate` …) bleiben
JSON-Zahlen.

- **In Anfragen** darf ein Dezimalwert weniger Nachkommastellen haben als erlaubt (`"12.5"` für 12,50&nbsp;EUR).
  Ein String in anderer Form ist der Feldfehler `Dezimalzahl` (Parameter `muster`), allein, ohne die übrigen Regeln
  des Felds. Eine JSON-Zahl ist **400** `ANFRAGE_UNGUELTIG`, ebenso eine Zahl oder ein Wahrheitswert in jedem
  anderen Textfeld. Ein Dezimalwert ist kein Text und wird nicht bereinigt
  ([ADR 0038](entscheidungen/0038-datum-als-string-und-strenges-lesen.md)): Leerraum und `""` sind der Feldfehler
  `Dezimalzahl`; fehlt der Wert, ist er `null`.
- **In Antworten** haben Beträge genau die Nachkommastellen ihrer Währung (`"12.50"` in EUR, `"12500"` in `ISK`),
  Prozente und Anteile ihre festen Stellen (`"50.0"`, `"2.50"`).

Die Währung steht einmal am Fachobjekt (z.&nbsp;B. `waehrung` am Vertrag), nicht an jedem Betrag
([ADR 0030](entscheidungen/0030-waehrung-je-haushalt.md)):

- **Innerhalb eines Fachobjekts** sind alle Beträge reine Dezimalwerte in seiner Währung, eingegebene wie berechnete
  (`"betrag": "12.34"`). Summen und andere Berechnungen macht das Backend, die SPA formatiert nur.
- **Außerhalb eines Fachobjekts**, in Übersichten und Listen über mehrere Objekte, haben Beträge Wert und Währung
  (Schema `Betrag`, nur in Antworten):

  ```json
  { "wert": "12.34", "waehrung": "EUR" }
  ```

  Summen über Objekte stehen in der Währung des Haushalts: Beträge in einer anderen rechnet das Backend beim Lesen
  mit den Referenzkursen der EZB um, gespeichert wird nur der Betrag in der Währung des Objekts
  ([ADR 0033](entscheidungen/0033-summen-in-der-haushaltswaehrung.md)). Welcher Kurs gilt und was ohne Kurs passiert,
  steht beim Endpunkt, z.&nbsp;B. in der [Übersicht der Verträge](api/vertraege.md#übersicht-der-verträge).
- **Währungen** sind ISO-Codes aus dem Schema `Waehrung`, in der Reihenfolge des Designs: `EUR`, `USD`, `GBP`, `CHF`,
  `DKK`, `SEK`, `NOK`, `PLN`, `CZK`, `HUF`, `RON`, `ISK`, `TRY`. Jeder Haushalt hat eine Währung, die neue Fachobjekte
  vorbelegt; gespeichert wird die des Objekts, ein Wechsel des Haushalts ändert nichts Bestehendes.
- **Nachkommastellen** je Währung nach ISO 4217: 2, bei `ISK` 0. Werte haben höchstens so viele und dürfen negativ
  sein, wo nichts anderes steht; in Antworten stehen sie mit genau so vielen (siehe oben). Mehr als 2 lehnt die
  Feldregel `Digits` ab, mehr als die Währung hat die Regel `Nachkommastellen` des Objekts (Parameter `stellen`);
  gerundet wird eine Eingabe nie.
  Wechselt ein Objekt seine Währung, passt das Backend seine Beträge an deren Stellen an (kaufmännisch gerundet, nicht
  umgerechnet: aus 12,50 EUR werden 13 ISK), statt sie abzulehnen.
- **Rundung:** Berechnete Beträge rechnet das Backend ungerundet und rundet erst bei der Ausgabe kaufmännisch auf die
  Stellen der Währung (2,345 → 2,35); verbindlich ist nur der Betrag je Abbuchung, umgerechnete Werte und Summen
  können um wenige Cent abweichen ([ADR 0011](entscheidungen/0011-rundung-von-geldbetraegen.md)).
- Ungültige Werte erscheinen in `felder`, z.&nbsp;B.
  `{ "feld": "preise[0].betrag", "code": "Dezimalzahl", "parameter": { "muster": "^-?[0-9]+(\\.[0-9]+)?$" } }`,
  `{ "feld": "preise[0].betrag", "code": "Digits", "parameter": { "integer": 17, "fraction": 2 } }`,
  `{ "feld": "preise[0].betrag", "code": "Positive", "parameter": {} }`,
  `{ "feld": "preise[0].betrag", "code": "Nachkommastellen", "parameter": { "stellen": 0 } }` oder
  `{ "feld": "waehrung", "code": "ErlaubteWaehrung", "parameter": { "waehrungen": ["EUR", "USD", …] } }`. Eine
  unbekannte Währung ist ein solcher Feldfehler, kein `ANFRAGE_UNGUELTIG`.

Fachliche Daten (Buchungsdatum, Vertragsbeginn) sind Datumswerte ohne Uhrzeit, im JSON ein String in der Form
`JJJJ-MM-TT` (ISO-8601, `2026-10-31`). „Heute“ bestimmt das Backend in der Zeitzone Europe/Berlin. Zeitstempel sind
ISO-8601 in UTC (`2026-10-31T19:21:54Z`). In Anfragen gilt für jedes Datum
([ADR 0038](entscheidungen/0038-datum-als-string-und-strenges-lesen.md)):

- **Form:** genau `JJJJ-MM-TT` mit führenden Nullen, und den Tag muss es geben. `17.12.2026`, `2026-1-7`,
  `20261217`, `2026-12-17T00:00:00Z`, `2026-02-30`, Leerraum und `""` sind der Feldfehler `Datum` mit dem Muster als
  `parameter.muster` (`^[0-9]{4}-[0-9]{2}-[0-9]{2}$`), allein, ohne die übrigen Regeln des Felds. Ein Datum ist kein
  Text und wird nicht bereinigt; fehlt es, ist es `null`. Eine Zahl oder Liste ist `ANFRAGE_UNGUELTIG`.
- **Grenzen:** zwischen `1900-01-01` und `2199-12-31`, sonst Feldfehler `PlausiblesDatum` mit diesen Grenzen als
  `parameter.von` und `parameter.bis`.

In der OpenAPI steht an jedem Datum einer Anfrage `format: date` und das Muster als `pattern`, in `x-regeln` die
Regeln `Datum` und `PlausiblesDatum`.

## Fachendpunkte

Regeln für alle Endpunkte der Fachmodule (Verträge, Finanzen …); die Endpunkte selbst stehen im Dokument des
Moduls (siehe oben).

- **Methoden:** `GET` liest, `POST` legt an (**201** mit `Location`-Header und dem angelegten
  Objekt), `PUT` ändert mit dem ganzen Objekt (**200** mit dem geänderten Objekt), `DELETE` löscht
  (**204**). Kein `PATCH`. Ausnahme: Berechnungen ohne Speichern mit Formularwerten im Body (z.&nbsp;B.
  `POST /api/vertraege/vorschau`) antworten mit **200** ohne `Location`, ebenso Aktionen auf ein Verb
  (siehe [Endpunkte](#endpunkte)).
- **IDs:** UUIDs im Standardformat als String, z.&nbsp;B. `2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b`, im Pfad
  wie im JSON. Eine ID in anderem Format ergibt **400** `ANFRAGE_UNGUELTIG`, eine unbekannte oder fremde
  ID **404** `NICHT_GEFUNDEN`. Pfade liegen unter dem Pfad des Moduls (siehe [Komponenten](#komponenten)).
- **Gleichzeitige Änderungen:** Jedes Objekt hat eine `version`. Die SPA schickt sie beim `PUT` im
  Body zurück (Pflichtfeld, fehlt sie: **400** `VALIDIERUNG`) und beim `DELETE` als Parameter
  (`?version=3`, Pflicht, fehlt sie: **400** `ANFRAGE_UNGUELTIG`); ist sie veraltet, weil ein anderes
  Mitglied inzwischen geändert hat, antwortet das Backend mit **409** `KONFLIKT`, ändert bzw. löscht
  nichts, und die SPA lädt neu. So geht keine Änderung unbemerkt verloren. Die
  Antwort auf das `PUT` enthält die neue `version` für die nächste Änderung; ein `PUT` ohne
  tatsächliche Änderung lässt sie gleich. Mitgeschickte Felder, die nur in der Antwort stehen (z.&nbsp;B.
  `id`, berechnete Werte), ignoriert das Backend.
- **Paging** nur, wo Listen groß werden können. Dann `Pageable` als Parameter (`?page=0&size=20&sort=…`)
  und `Page` als Antwort; ausgeliefert als `{"content": [...], "page": {"size", "number",
  "totalElements", "totalPages"}}`. Ausnahme: Listen mit Summen je Monat kommen monatsweise, ein Kalendermonat je Antwort
  ([Buchungen auflisten](api/finanzen.md#buchungen-auflisten),
  [ADR 0056](entscheidungen/0056-buchungen-monatsweise-abrufen.md)).

## Registrierung

Die Registrierung hat zwei Schritte: Schritt 1 legt nur das Konto an und meldet den Nutzer an, Schritt 2 richtet den
Haushalt mit Währung und Komponenten ein ([Haushalt einrichten](#haushalt-einrichten)). Ein Nutzer ohne Haushalt ist
ein gültiger Zwischenzustand: Meldet er sich in Schritt 2 ab, geht es nach der nächsten Anmeldung dort weiter.

`POST /api/registrierung` (CSRF-Token nötig):

```json
{
  "email": "max@example.org",
  "passwort": "Geheim123!",
  "vorname": "Max",
  "name": "Muster",
  "sprache": "de",
  "format": "de-DE"
}
```

Antworten: **201** angelegt, **400** ungültige Daten (`VALIDIERUNG`, auch bei einem Verstoß gegen die
[Passwortrichtlinie](#passwortrichtlinie)) oder von Keycloak aus einem anderen Grund abgelehnt
(`REGISTRIERUNG_ABGELEHNT`), **409** E-Mail bereits vergeben
(`EMAIL_BEREITS_VERGEBEN`), **500** auch ohne [Passwortrichtlinie](#passwortrichtlinie), **503** Keycloak
antwortet nicht rechtzeitig (`KEYCLOAK_NICHT_ERREICHBAR`).
Nach 201 ist der Nutzer direkt angemeldet, noch ohne Haushalt. Nach 503 kann das Konto in Keycloak trotzdem angelegt
worden sein, siehe [Betrieb](betrieb.md#konten-und-registrierung).

Alle Textfelder sind Pflicht und höchstens 255 Zeichen lang. Welche Regeln für das Passwort gelten, liefert die
[Passwortrichtlinie](#passwortrichtlinie); geprüft wird sie nur von Keycloak. `sprache` und `format` sind ebenfalls
Pflicht, Werte und Feldfehler wie unter [Profil](#profil); die SPA belegt sie aus dem Browser vor.

Was bei der Registrierung intern passiert und was bei Fehlern zu tun ist, steht unter
[Betrieb](betrieb.md#konten-und-registrierung).

### Passwortrichtlinie

Die Regeln für Passwörter legt die Passwortrichtlinie des Realms in Keycloak fest
([ADR 0026](entscheidungen/0026-passwortrichtlinie-aus-keycloak.md)). `GET /api/nutzer/passwortrichtlinie`
(öffentlich) liefert sie im Format der [Feldregeln](#feldregeln), damit die SPA vor dem Absenden prüft, ohne die
Regeln fest einzutragen. Gilt für die Registrierung und später für das Ändern des Passworts.

```json
{
  "regeln": [
    { "code": "Size", "parameter": { "min": 8 } },
    { "code": "NichtEmail", "parameter": {} },
    { "code": "Ziffern", "parameter": { "min": 1 } },
    { "code": "Grossbuchstaben", "parameter": { "min": 1 } },
    { "code": "Kleinbuchstaben", "parameter": { "min": 1 } },
    { "code": "Sonderzeichen", "parameter": { "min": 1 } },
    { "code": "PasswortHistorie", "parameter": { "anzahl": 3 } }
  ]
}
```

| `code`                 | `parameter` | Regel (Keycloak)                                                  | Vorab prüfbar |
|------------------------|-------------|-------------------------------------------------------------------|---------------|
| `Size`                 | `min`       | mindestens so viele Zeichen (`length`)                            | ja            |
| `Size`                 | `max`       | höchstens so viele Zeichen (`maxLength`)                          | ja            |
| `Ziffern`              | `min`       | mindestens so viele Ziffern (`digits`)                            | ja            |
| `Kleinbuchstaben`      | `min`       | mindestens so viele Kleinbuchstaben (`lowerCase`)                 | ja            |
| `Grossbuchstaben`      | `min`       | mindestens so viele Großbuchstaben (`upperCase`)                  | ja            |
| `Sonderzeichen`        | `min`       | mindestens so viele Zeichen, die weder Buchstabe noch Ziffer sind (`specialChars`) | ja |
| `Pattern`              | `regexp`    | das ganze Passwort passt auf den Ausdruck (`regexPattern`)        | ja            |
| `NichtEmail`           | –           | nicht gleich der E-Mail-Adresse (`notUsername`, `notEmail`)       | ja            |
| `EnthaeltNichtEmail`   | –           | enthält die E-Mail-Adresse nicht (`notContainsUsername`)          | ja            |
| `PasswortHistorie`     | `anzahl`    | keines der letzten Passwörter (`passwordHistory`)                 | nein          |
| `PasswortHistorieTage` | `tage`      | kein Passwort der letzten Tage (`passwordAge`)                    | nein          |
| `NichtGesperrt`        | –           | nicht auf der Sperrliste des Servers (`passwordBlacklist`)        | nein          |

Regeln, die nicht vorab prüfbar sind, kann die SPA als Hinweis zeigen; verletzt meldet sie nur Keycloak beim
Absenden. Regeln ohne Bezug zum Inhalt (Hashing, Ablauf des Passworts) fehlen. Eine Regel, die das Backend nicht
kennt, kommt mit ihrer Keycloak-ID als `code` (und ihrem Wert als `wert`); sie gehört dann hier ergänzt. Das Backend
liest die Richtlinie höchstens alle fünf Minuten neu, eine Änderung im Realm wirkt also nach spätestens fünf
Minuten. Antworten: **200** mit mindestens einer Regel, **500** `INTERNER_FEHLER` wenn das Backend keine Richtlinie
mit Regeln findet, **503** Keycloak antwortet nicht rechtzeitig (`KEYCLOAK_NICHT_ERREICHBAR`).

Eine leere Liste gibt es nicht: Ohne Richtlinie nähme Keycloak jedes Passwort an. Fehlt sie (oder darf das Backend
sie nicht lesen, siehe [Betrieb](betrieb.md#rolle-view-realm-nachtragen)), ist das ein Fehler der Umgebung: Der
Endpunkt antwortet mit 500, ebenso `POST /api/registrierung`, ohne ein Konto anzulegen. Die SPA zeigt bei jedem
Fehler den Hinweis, dass die Anforderungen an das Passwort nicht geladen werden konnten, mit „Erneut versuchen“, und
sperrt die Registrierung. Die Ursache steht im Log; eine Korrektur im Realm wirkt sofort, eine fehlende Richtlinie
wird nicht zwischengespeichert.

Lehnt Keycloak ein Passwort ab, antwortet das Backend mit **400** `VALIDIERUNG` und einem Feldfehler am Feld des
Passworts (bei der Registrierung `passwort`), mit `code` und `parameter` der verletzten Regel wie oben:

```json
{ "feld": "passwort", "code": "Grossbuchstaben", "parameter": { "min": 1 } }
```

Keycloak nennt nur die **erste** verletzte Regel (in der Reihenfolge der Richtlinie), es gibt also höchstens einen
solchen Feldfehler. Lässt sich die Ablehnung keiner Regel der Richtlinie zuordnen (z.&nbsp;B. weil sie gerade
geändert wurde), bleibt es beim allgemeinen Code des Endpunkts (`REGISTRIERUNG_ABGELEHNT`).

## Haushalt einrichten

`POST /api/haushalt` (angemeldet, CSRF-Token nötig) ist Schritt 2 der Registrierung: Er legt den Haushalt des
angemeldeten Nutzers an, mit ihm als einzigem Mitglied.

```json
{ "waehrung": "EUR", "komponenten": ["VERTRAGSUEBERSICHT", "PORTFOLIO"] }
```

`waehrung` ist die Währung des Haushalts: Vorbelegung neuer Verträge und Zielwährung der Summen
([Geldbeträge](#geldbeträge-und-datum)). `komponenten` sind die gebuchten
[Komponenten](#komponenten). Antworten:

- **201** mit `Location: /api/haushalt` und dem [Haushalt](#haushalt) (Schema `HaushaltAntwort`), die Fachmodule
  der gewählten Komponenten sind sofort freigeschaltet.
- **400** `VALIDIERUNG`: `waehrung` fehlt (`NotNull`) oder ist nicht erlaubt (`ErlaubteWaehrung`), keine Komponente
  (`komponenten`, `NotEmpty`)
- **400** `ANFRAGE_UNGUELTIG`: unbekannte Komponente oder `null` in der Liste
- **409** `KONFLIKT`: Der Nutzer hat schon einen Haushalt (z.&nbsp;B. doppelt abgeschickt); die SPA lädt den
  [Haushalt](#haushalt) neu.

## Haushalt

`GET /api/haushalt` (angemeldet) liefert den ganzen Haushalt des angemeldeten Nutzers (Schema `HaushaltAntwort`), die
Komponenten sortiert:

```json
{ "waehrung": "EUR", "komponenten": ["FINANZUEBERSICHT", "PORTFOLIO"], "version": 2 }
```

`waehrung` belegt neue Verträge vor und ist die Zielwährung der Summen ([Geldbeträge](#geldbeträge-und-datum)),
`komponenten` sind die gebuchten [Komponenten](#komponenten).

- **404** `KEIN_HAUSHALT` (auch bei den Änderungen unten): Der Nutzer hat noch keinen Haushalt eingerichtet (Schritt 2
  der Registrierung fehlt, z.&nbsp;B. nach „Abmelden“ dort); die SPA zeigt diesen Schritt
  ([Haushalt einrichten](#haushalt-einrichten)).

Geändert wird der Haushalt in Teilen, je Teil ein `PUT` (CSRF-Token nötig) mit der zuletzt gelesenen `version`; jedes
antwortet mit **200** und dem ganzen Haushalt mit der neuen `version`. Dieselben Werte noch einmal ändern nichts, auch
nicht die `version`. Die `version` gilt für den ganzen Haushalt (ADR [0034](entscheidungen/0034-haushalt-als-eine-ressource.md)):
Nach einer Änderung des einen Teils ist die `version` des anderen veraltet (**409** `KONFLIKT`), auch wenn sich später
etwas anderes am Haushalt ändert (z.&nbsp;B. Mitglieder). Die SPA übernimmt deshalb nach jedem Speichern die `version`
aus der Antwort und lädt bei 409 neu.

`PUT /api/haushalt/waehrung` ändert die Währung, z.&nbsp;B. unter „Einstellungen › Währung“: Body
`{ "waehrung": "EUR", "version": 2 }` (Schema `HaushaltWaehrungAenderung`). Bestehende Daten ändern sich nicht:
Verträge behalten ihre Währung. Summen folgen der neuen Währung, weil das Backend sie beim Lesen berechnet und umrechnet.

- **400** `VALIDIERUNG`: `waehrung` fehlt (`NotNull`) oder ist nicht erlaubt (`ErlaubteWaehrung`), `version` fehlt
- **409** `KONFLIKT`: `version` veraltet

`PUT /api/haushalt/komponenten` ersetzt die gebuchten Komponenten, z.&nbsp;B. unter „Einstellungen › Komponenten“: Body
`{ "komponenten": ["FINANZUEBERSICHT", "PORTFOLIO"], "version": 2 }` (Schema `HaushaltKomponentenAenderung`).

- **400** `VALIDIERUNG`: keine Komponente (`komponenten`, `NotEmpty`) oder `version` fehlt
- **400** `ANFRAGE_UNGUELTIG`: unbekannte Komponente oder `null` in der Liste
- **409** `KONFLIKT`: `version` veraltet

## Profil

`GET /api/nutzer/ich` (angemeldet) liefert das Profil des angemeldeten Nutzers (Schema `ProfilAntwort`):

```json
{
  "vorname": "Max",
  "name": "Muster",
  "email": "max@example.org",
  "sprache": "de",
  "format": "de-DE",
  "version": 0
}
```

`vorname`, `name` und `email` stehen im Konto in Keycloak und kommen aus dem Token der Anmeldung. `sprache` und
`format` gehören zur Person und stehen nur in der Datenbank
([ADR 0036](entscheidungen/0036-sprache-und-format-am-nutzer.md)):

- **`sprache`:** Sprache der Oberfläche und der Mails, die das Backend verschickt. BCP-47-Tag aus dem Schema `Sprache`:
  `de`, `en`.
- **`format`:** Darstellung von Datum, Zahlen und Beträgen in den Clients, unabhängig von der Sprache.
  BCP-47-Tag aus dem Schema `Format`: `de-DE`, `en-GB`, `en-US`; die SPA gibt es an `Intl` weiter. Das Backend wertet
  es nie aus: Die API bleibt bei den Formaten unter [Geldbeträge und Datum](#geldbeträge-und-datum).

Beides ist ein Vorschlag an die Clients: Die SPA übernimmt ihn, eine App darf den Einstellungen des Geräts folgen.
Bestehende Konten haben `de` und `de-DE`.

Geändert wird je Teil ein `PUT` (CSRF-Token nötig) mit der zuletzt gelesenen `version`, z.&nbsp;B. unter „Einstellungen
› Sprache und Format“; jedes antwortet mit **200** und dem ganzen Profil mit der neuen `version`. Dieselben Werte
noch einmal ändern nichts, auch nicht die `version`. Wie beim [Haushalt](#haushalt) gilt die `version` für Sprache und
Format zusammen: Nach einer Änderung der Sprache ist die `version` für das Format veraltet. Die SPA übernimmt deshalb
nach jedem Speichern die `version` aus der Antwort und lädt bei 409 neu.

`PUT /api/nutzer/ich/sprache`: Body `{ "sprache": "en", "version": 0 }` (Schema `NutzerSpracheAenderung`).

- **400** `VALIDIERUNG`: `sprache` fehlt (`NotNull`) oder ist nicht erlaubt
  (`{ "feld": "sprache", "code": "ErlaubteSprache", "parameter": { "sprachen": ["de", "en"] } }`), `version` fehlt
- **409** `KONFLIKT`: `version` veraltet

`PUT /api/nutzer/ich/format`: Body `{ "format": "en-GB", "version": 0 }` (Schema `NutzerFormatAenderung`).

- **400** `VALIDIERUNG`: `format` fehlt (`NotNull`) oder ist nicht erlaubt
  (`{ "feld": "format", "code": "ErlaubtesFormat", "parameter": { "formate": ["de-DE", "en-GB", "en-US"] } }`),
  `version` fehlt
- **409** `KONFLIKT`: `version` veraltet

Ein unbekannter Wert ist ein solcher Feldfehler, kein `ANFRAGE_UNGUELTIG`, auch der Name einer Konstante (`DE_DE`).

## Daten exportieren

Der Nutzer bekommt alle seine Daten als ZIP mit CSV-Dateien per Mail an die Adresse seines Kontos
([ADR 0041](entscheidungen/0041-datenexport-im-hintergrund.md)). Zusammengestellt und verschickt wird im Hintergrund;
die SPA fordert nur an und zeigt den Stand. Einen Download gibt es nicht.

`POST /api/nutzer/ich/export` (angemeldet, CSRF-Token nötig, ohne Body und ohne Passwort) fordert den Export an:
**202** mit dem Stand. Ist schon einer offen, entsteht kein zweiter und die Antwort nennt den offenen.

- **429** `EXPORT_ZU_FRUEH`: Der letzte Export wurde vor weniger als 24 Stunden verschickt. Nach `FEHLGESCHLAGEN` geht
  es sofort wieder.

`GET /api/nutzer/ich/export` (angemeldet) liefert den Stand des letzten Exports: **200** (Schema `DatenexportAntwort`).

```json
{ "status": "OFFEN", "angefordertAm": "2026-12-20T09:30:00Z", "erneutMoeglichAb": null }
```

`erneutMoeglichAb` ist nur bei `VERSENDET` gesetzt: 24 Stunden nach dem Versand, auch wenn der Zeitpunkt schon vorbei
ist. Die SPA sperrt den Knopf bis dahin und rechnet die Dauer nicht selbst; verbindlich prüft das Backend (429).

| `status`         | Bedeutung                                                                             |
|------------------|---------------------------------------------------------------------------------------|
| `KEINER`         | noch nie angefordert, `angefordertAm` ist `null`                                      |
| `OFFEN`          | angefordert; meist nach Sekunden verschickt, bei Fehlern nach bis zu zwei weiteren Versuchen (1 und 5 Minuten Pause) |
| `VERSENDET`      | der Mailserver hat die Mail angenommen                                                |
| `FEHLGESCHLAGEN` | alle drei Versuche sind gescheitert, der Nutzer kann neu anfordern                    |

**Inhalt:** eine Datei mit den Angaben des Kontos und, wenn der Nutzer einen Haushalt hat, dessen Daten:
der Haushalt selbst und die Dateien der Fachmodule, auch von ausgeschalteten Komponenten. Andere Mitglieder des Haushalts
kommen nicht vor, ihre privaten Bankkonten auch nicht ([Sichtbarkeit](api/finanzen.md#sichtbarkeit)). `LIESMICH.txt` erklärt Dateien und Format in der Sprache des Kontos; Datei- und Spaltennamen sind
immer deutsch.

## Konto löschen

`POST /api/nutzer/ich/loeschung` (angemeldet, CSRF-Token nötig) löscht das Konto des angemeldeten Nutzers sofort und
endgültig, bestätigt mit seinem Passwort. `POST` statt `DELETE`, weil das Passwort in den Body gehört.

```json
{ "passwort": "Geheim123!" }
```

Das Backend prüft das Passwort bei Keycloak, löscht dann in einer Transaktion den Nutzer und, wenn er das letzte
Mitglied war, seinen Haushalt mit allen Fachdaten (ein Nutzer ohne Haushalt, etwa in Schritt 2 der Registrierung, kann
sein Konto ebenso löschen), und erst danach das Konto in Keycloak. Bleibt der Haushalt mit anderen Mitgliedern, löscht
es von den Fachdaten nur die Bankkonten, deren Inhaber der Nutzer ist, private und für den Haushalt sichtbare, mit
Buchungen, Salden und Importen ([Sichtbarkeit](api/finanzen.md#sichtbarkeit)); die anderen Mitglieder sehen die
sichtbaren danach nicht mehr. Welche das sind, kennt die SPA aus der [Liste der Bankkonten](api/finanzen.md#bankkonten-auflisten)
(`inhaberId`, `sichtbarFuerHaushalt`). Danach ist die Session in
jedem Fall beendet. Antworten:

- **200** `{ "kontoGeloescht": true }`: Daten und Konto sind gelöscht.
- **200** `{ "kontoGeloescht": false }`: Die Daten sind gelöscht, das Konto in Keycloak nicht (Keycloak hat beim
  Löschen nicht geantwortet oder einen Fehler gemeldet). Die SPA bittet den Nutzer, sich an den Support zu wenden; der
  entfernt das Konto ([Betrieb](betrieb.md#konto-löschen)). Meldet sich der Nutzer vorher an, weist die Anmeldung ihn
  mit `KONTO_UNVOLLSTAENDIG` ab.
- **400** `VALIDIERUNG`: `passwort` fehlt (`NotEmpty`) oder ist falsch: Feldfehler
  `{ "feld": "passwort", "code": "PasswortFalsch", "parameter": {} }`. Bewusst nicht 401, denn die SPA leitet jedes 401
  zur Anmeldung um. Die Session bleibt.
- **403** `ANMELDUNG_GESPERRT`: Keycloak hat das Konto nach zu vielen Fehlversuchen vorübergehend gesperrt (die
  Passwortprüfung zählt dazu wie die Anmeldung).
- **503** `KEYCLOAK_NICHT_ERREICHBAR`: Keycloak antwortet bei der Passwortprüfung nicht rechtzeitig.
- **500** `INTERNER_FEHLER`: Das Löschen in der Datenbank ist gescheitert.

Bei 400, 403, 503 und 500 ist nichts gelöscht und die Session gilt weiter.

Andere Sitzungen desselben Nutzers (z.&nbsp;B. auf einem zweiten Gerät) gelten noch, bis das Backend sie bei Keycloak
erneuert (spätestens nach Ablauf des Access Tokens, siehe [Sitzung](#sitzung)); bis dahin sind die Fachdaten dort
leer.
