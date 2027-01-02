# Architektur

Das Gesamtbild auf einer Seite: welche Dienste miteinander sprechen, welche Module es gibt und wo die Daten
liegen. Die Details stehen in den verlinkten Abschnitten und [Entscheidungen](entscheidungen/README.md).

## Kontext und Verteilung

Betrieb per Compose (`betrieb/compose.yaml`):

```mermaid
flowchart LR
    browser([Browser])
    ezb[EZB Data API]
    smtp[SMTP-Server des Betreibers]
    subgraph compose[Compose-Netz]
        frontend["frontend<br>nginx mit der SPA"]
        backend["backend<br>Profil prod"]
        keycloak[keycloak]
        postgres[("postgres<br>Datenbanken haushaltsbuch und keycloak")]
    end
    browser -- "HTTP, einziger veröffentlichter Port" --> frontend
    frontend -- "/api, /actuator/…" --> backend
    backend -- "Datenbank haushaltsbuch" --> postgres
    backend -- "Token-Endpunkt (Password Grant), Admin API, Health über Discovery" --> keycloak
    keycloak -- "Datenbank keycloak" --> postgres
    backend -. "HTTPS, nur bei Bedarf" .-> ezb
    backend -. "SMTP mit STARTTLS, Mails" .-> smtp
```

Erreichbar ist nur `frontend`: nginx liefert die SPA aus und leitet `/api` und die öffentlichen
Actuator-Endpunkte an das Backend weiter, sodass SPA und API auf demselben Origin liegen
([ADR 0019](entscheidungen/0019-auslieferung-ueber-nginx.md)). Backend, Keycloak und PostgreSQL bleiben im
internen Netz; die Wechselkurse holt das Backend selbst bei der EZB, Mails schickt es über den SMTP-Server des
Betreibers ([ADR 0040](entscheidungen/0040-mailversand.md)).

Lokal startet `compose.yaml` nur PostgreSQL, Keycloak und Mailpit (fängt alle Mails ab). Das Backend läuft direkt auf dem Rechner
(`./mvnw spring-boot:run`, Profil `dev`), die SPA über den Dev-Server von Angular, dessen Proxy dieselben Pfade an das
Backend weiterleitet wie nginx. Details: [Betrieb per Compose](betrieb.md#betrieb-per-compose) und
[Docker Compose](betrieb.md#docker-compose).

## Module

Paketiert nach fachlichen Themen, nicht nach technischen Schichten. Jedes direkte Unterpaket von
`de.bochmann.haushaltsbuch` mit `@ApplicationModule` ist ein Spring-Modulith-Modul (das Paket `kontoauszug` gehört
der Bibliothek, siehe unten):

```
de.bochmann.haushaltsbuch
├── finanzen     Bankkonten, Buchungen, Kontoimporte
├── vertraege    Verträge, Laufzeiten, Kündigungsfristen
├── kategorien   Kategorienkatalog des Haushalts für Verträge und Buchungen
├── versorgung   Strom, Gas, Wasser, Abschläge, Zählerstände
├── portfolio    Depots, Positionen, Kurse
├── haushalt     Haushalt, Mitglieder, gebuchte Komponenten
├── nutzer       Registrierung, Profil, Datenexport, Konto löschen
├── anmeldung    Anmeldung, Sitzung, Security-Konfiguration, alle Zugriffe auf Keycloak
└── shared       Angemeldeter Nutzer (security), Fehlerbehandlung, Fach-Entities und Trennung der Haushalte
                 (fachdaten), Geld und Währung (geld), Wechselkurse der EZB (wechselkurse), Clock (zeit),
                 Bereinigung von Texten (eingabe), Mailversand (mail), Datenexport (export), Stage (systemstatus),
                 OpenAPI-Beschreibung (openapi),
                 gemeinsame Typen (z. B. Komponente, GemeinsamerBereich)
```

Abhängigkeiten zwischen den Modulen, erzeugt von `ModularityTests` (nur zwischen den Markern, nicht von Hand
ändern):

<!-- module:anfang -->
```mermaid
flowchart LR
    anmeldung["Anmeldung"]
    finanzen["Finanzen"]
    haushalt["Haushalt"]
    kategorien["Kategorien"]
    nutzer["Nutzer"]
    shared["Shared"]
    vertraege["Verträge"]
    subgraph ohneCode["Ohne Code"]
        portfolio["Portfolio"]:::leer
        versorgung["Versorgung"]:::leer
    end
    anmeldung --> shared
    finanzen --> anmeldung
    finanzen -. "hört auf HaushaltGeloescht, MitgliedEntfernt" .-> haushalt
    finanzen --> kategorien
    finanzen --> shared
    haushalt --> anmeldung
    haushalt --> shared
    kategorien -. "hört auf HaushaltAngelegt, HaushaltGeloescht" .-> haushalt
    kategorien --> shared
    nutzer --> anmeldung
    nutzer --> haushalt
    nutzer --> shared
    vertraege -. "hört auf HaushaltGeloescht" .-> haushalt
    vertraege --> kategorien
    vertraege --> shared
    classDef leer stroke-dasharray: 5 5
```
<!-- module:ende -->

Durchgezogen: Aufruf oder Typ des anderen Moduls; gestrichelt: nur über Ereignisse
([Ereignisse zwischen Modulen](entwicklung.md#ereignisse-zwischen-modulen)); gestrichelter Rahmen: Modul ohne
Code. Regeln für Module und ihren Aufbau: [Module](entwicklung.md#module).

Den Kategorienkatalog nutzen Verträge und später Buchungen gemeinsam; er ist ein eigenes Modul, weil
Vertrags- und Finanzübersicht einzeln gebucht werden ([ADR 0057](entscheidungen/0057-ein-kategorienkatalog-je-haushalt.md)).

Kontoauszüge liest das Modul `finanzen` mit der eigenen Kotlin-Bibliothek
[Haushaltsbuch-Kontoauszug-Import](https://github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import); Dubletten,
Anfangsbestand, Ausgleich und Speichern bleiben im Backend
([ADR 0043](entscheidungen/0043-kontoauszuege-in-kotlin-bibliothek.md)). Den Bankkatalog der Bibliothek nutzt
`finanzen.bank` schon beim Anlegen eines Bankkontos ([ADR 0044](entscheidungen/0044-bankkonten-bank-und-sichtbarkeit.md)).

## Datenhaltung

- Eine PostgreSQL-Instanz mit zwei Datenbanken: `haushaltsbuch` für die Anwendung und `keycloak` für Keycloak.
- Alle Module teilen sich in `haushaltsbuch` ein Schema; jede Tabelle beginnt mit dem Präfix ihres Moduls
  ([Datenbank](entwicklung.md#datenbank)). Fremdschlüssel gibt es nur innerhalb eines Moduls
  ([ADR 0005](entscheidungen/0005-keine-fremdschluessel-ueber-module.md)).
- Fachdaten gehören dem Haushalt und werden per Hibernate-`@TenantId` getrennt
  ([ADR 0006](entscheidungen/0006-haushaltstrennung-per-tenantid.md)).
- Die Sessions liegen in der Datenbank (Spring Session, Tabellen `spring_session…`, angelegt vom Modul
  `anmeldung`; [ADR 0002](entscheidungen/0002-anmeldung-ueber-backend.md)).
- Wechselkurse werden nicht gespeichert, sie liegen nur im Speicher
  ([ADR 0031](entscheidungen/0031-wechselkurse-nur-im-cache.md)).

Tabellen und Spalten: [Datenmodell](datenmodell.md).

## Anmeldung in Kürze

1. Die SPA zeigt ein eigenes Formular und schickt E-Mail und Passwort an `POST /api/anmeldung`.
2. Das Backend prüft sie bei Keycloak per Password Grant; die SPA sieht nie ein Token.
3. Bei Erfolg legt das Backend eine Session an, die SPA hält nur das Session-Cookie.
4. Welche Fachmodule erlaubt sind, ergibt sich aus den gebuchten Komponenten des Haushalts in unserer
   Datenbank, nicht aus Keycloak-Rollen.
5. Registrierung und Konto löschen gehen ebenfalls über das Backend (Admin API von Keycloak).

Details: [Anmeldung und Zugriffsschutz](api.md#anmeldung-und-zugriffsschutz),
ADR [0002](entscheidungen/0002-anmeldung-ueber-backend.md), [0003](entscheidungen/0003-komponenten-statt-keycloak-rollen.md)
und [0009](entscheidungen/0009-nur-session-anmeldung.md).

## Querschnitt

- [Trennung der Haushalte](entwicklung.md#trennung-der-haushalte)
- [Ereignisse zwischen Modulen](entwicklung.md#ereignisse-zwischen-modulen)
- [Fehler im Code](entwicklung.md#fehler-im-code) und [Fehlerantworten](api.md#fehlerantworten)
- [Geldbeträge und Datum im Code](entwicklung.md#geldbeträge-und-datum-im-code)
- [OpenAPI-Beschreibung](entwicklung.md#openapi-beschreibung)
- [Jobs](entwicklung.md#jobs) und [Datenexport](entwicklung.md#datenexport)
- [Logs](entwicklung.md#logs)
