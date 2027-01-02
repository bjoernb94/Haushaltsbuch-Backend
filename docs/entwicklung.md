# Entwicklung

Konventionen für die Arbeit am Backend: Module, Fachdaten, Datenbank, Tests und Git. Die
Gründe für die wichtigsten Entscheidungen stehen unter [Entscheidungen](entscheidungen/README.md).

## Module

Paketiert nach fachlichen Themen, nicht nach technischen Schichten. Jedes direkte Unterpaket von
`de.bochmann.haushaltsbuch` ist ein Spring-Modulith-Modul, deklariert in seiner `package-info.java`
(Übersicht und Diagramm: [Architektur](architektur.md#module)). Ohne `@ApplicationModule` ist ein Paket kein Modul
(`spring.modulith.detection-strategy` in `application.yml`), weil die Bibliothek Kontoauszug-Import ihr Paket
`de.bochmann.haushaltsbuch.kontoauszug` mitbringt ([ADR 0044](entscheidungen/0044-bankkonten-bank-und-sichtbarkeit.md)).
Regeln, die `ModularityTests` prüft:

- Nur das Wurzelpaket eines Moduls ist seine öffentliche API; Unterpakete sind intern.
- Keine zyklischen Abhängigkeiten zwischen Modulen.
- `shared` hängt von keinem anderen Modul ab. Andere Module dürfen sein Wurzelpaket und die Unterpakete mit
  `@NamedInterface` in ihrer `package-info.java` nutzen (`fachdaten`, `fehler`, `geld` …); der Rest ist intern
  ([ADR 0035](entscheidungen/0035-modul-anmeldung.md)). Ein neues Unterpaket ist erst nutzbar, wenn es so
  freigegeben ist; nur Querschnittstypen, die mehrere Module brauchen, gehören nach `shared`.
- Braucht ein Modul Daten aus einem Modul, das von ihm abhängt, definiert es eine Schnittstelle, die das andere
  Modul implementiert (Beispiele: `shared.fachdaten.HaushaltAbfrage`, `anmeldung.KomponentenAbfrage`, beide
  implementiert in `haushalt`).
- Anmeldung, Sitzung, Security-Konfiguration und alle Zugriffe auf Keycloak liegen im Modul `anmeldung`; andere
  Module nutzen nur dessen Wurzelpaket (`Anmeldung`, `Identitaetsanbieter`, `KeycloakNichtErreichbarException`).

`ModularityTests` schreibt außerdem die Modul-Dokumentation: mit dem Documenter von Spring Modulith nach
[`docs/module`](module) (PlantUML, z.&nbsp;B. `components.puml` für den Überblick und `module-<name>.puml` je
Modul, dazu AsciiDoc mit den Komponenten je Modul) und das Moduldiagramm (Mermaid) in
[Architektur](architektur.md#module), dort nur zwischen den Markern `<!-- module:anfang -->` und
`<!-- module:ende -->`. Ändern sich Module oder Abhängigkeiten, gehören die neu erzeugten Dateien mit in den
Commit. Die GitHub Action schlägt fehl, wenn sie nicht dem eingecheckten Stand entsprechen.

### Aufbau eines Fachmoduls

Innerhalb eines Fachmoduls wird nach Themen in Unterpakete geteilt, jedes Thema mit allem, was
dazugehört (Entity, Repository, Service, Controller, DTOs). Ein Thema bekommt ein eigenes Paket,
sobald es eine eigene Entity oder einen eigenen Endpunkt hat oder eine in sich geschlossene fachliche
Aufgabe ist: reine Berechnungen ohne Spring (`berechnung`, bei mehreren Themen wieder mit
Unterpaketen) oder Regeln über mehrere Felder (`vertraege.vertrag.regeln`). Nach technischer Schicht wird nie
aufgeteilt, also keine Sammelpakete wie `dto` oder `validierung`. Beispiel `vertraege`:

```
vertraege
├── package-info.java   Modul-Deklaration; im Wurzelpaket nur, was andere Module nutzen dürfen
├── vertrag             Vertrag mit seinen Teilen (VertragPreis, VertragUnterbrechung …), VertragRepository,
│   │                   Vertragsangaben, VertragRegelpfade, Export
│   ├── ansicht         GET Liste, Übersicht und Vertrag: VertragAnsicht, Controller, Antworten
│   ├── bearbeitung     anlegen, ändern, wiederaufnehmen, löschen: VertragService, Controller, Anfragen
│   ├── regeln          Aggregatregeln (Vertragsregeln), Vorbedingungen der Wiederaufnahme
│   │                   (Wiederaufnahmeregeln) und die Schnittstellen, die Speichern und Vorschau teilen
│   │                   (Berechnungsangaben, Preisangabe …)
│   └── vorschau        POST /api/vertraege/vorschau: Controller, Service, Anfrage und Antwort
└── berechnung          Vertragsberechnung (Fassade: werte, wieGespeichert), Berechnungsgrundlage,
    │                   Vertragswerte; ohne Spring, mit Unit-Tests
    ├── laufzeit        Laufzeitberechnung (Status, Vertragsende, Kündigung, Wiederaufnahme),
    │                   Vertragsdaten, Zahlweise, Unterbrechung, Monate …
    ├── preis           Preisberechnung (aktueller Preis, Stufen, Prognose), Preisliste, Preisprognose …
    ├── kosten          Kostenberechnung (Abbuchungen und Kosten im Jahr), Kosten, Anteil, Einmalkosten
    └── uebersicht      Vertragsuebersicht: Kennzahlen über alle Verträge (Summen je Währung, Fristen)
```

- Die Endpunkte eines Fachmoduls beschreibt ein eigenes Dokument `docs/api/<modul>.md` (z.&nbsp;B.
  [`api/vertraege.md`](api/vertraege.md)), eingetragen in der Tabelle am Anfang von [`api.md`](api.md); was für
  alle Module gilt, bleibt in `api.md`.
- Klassen, die nur im eigenen Unterpaket gebraucht werden, bleiben package-private; was ein anderes
  Unterpaket braucht, ist `public`. Von außerhalb des Moduls sind Unterpakete trotzdem nicht
  erreichbar, das prüft `ModularityTests`.
- Unterpakete hängen nur in eine Richtung voneinander ab, ohne Zyklen: `vertraege.vertrag.bearbeitung` →
  `vertraege.vertrag.ansicht` → `vertrag` → `regeln` → `berechnung`, `vorschau` → `regeln`/`berechnung`, in
  `berechnung` `uebersicht` → Wurzel → `kosten` → `preis` → `laufzeit`. `vorschau` ist ein eigener Anwendungsfall
  neben `ansicht` und `bearbeitung`: Sie liest nur, speichert nichts und nutzt keine der beiden.
  Das gilt auch für Javadoc: Gegen die Richtung `{@code …}` statt `{@link …}`, sonst braucht es einen Import.
- **Lesen und Ändern getrennt** ([ADR 0049](entscheidungen/0049-themen-nach-lesen-und-aendern.md)): Hat ein Thema
  eine eigene Entity, lesende und ändernde Endpunkte und mehr als etwa 15 Klassen, teilt es sich in drei Stufen.
  - **Kern im Paket des Themas:** Entity mit ihren Teilen, Repository, Aggregatregeln, die Angaben, die die Entity
    übernimmt (`Bankkontoangaben`), und was andere Themen brauchen (Fassade, Schnittstellen, Jobs, Export).
  - **`ansicht`:** alles, was liest: Service, Controller für `GET`, Antworten.
  - **`bearbeitung`:** alles, was ändert: Service, Controller für `POST`, `PUT`, `DELETE`, Anfragen, Feldregeln der
    Anfragen.

  Richtung `bearbeitung` → `ansicht` → Kern; `bearbeitung` nutzt Antworten und Lesen aus `ansicht`. Andere Themen
  greifen nur auf den Kern zu. Anfragen bauen keine Teile der Entity, sondern liefern Angaben, aus denen die Entity
  sie baut (`VertragPreis.aus(Preisangabe, …)`). Engt eine Anfrage die Typen der Angaben ein, tut sie das in einer
  eigenen Schnittstelle in `bearbeitung` (`Vertragsformular`). Das prüft `PaketaufbauArchitekturTests`. Kleinere Themen
  (`finanzen.bank`) bleiben flach. Ein Unterpaket je Anwendungsfall mit eigenem Controller ist kein Schnitt nach
  Schicht. Beispiel `finanzen`:

  ```
  finanzen
  ├── bank                Bankkatalog (Bank, Banken, Dateiformat), BankAntwort
  ├── bankkonto           Bankkonto, Repository, Bankkontoregeln, SichtbareBankkonten, Fassade Bankkonten
  │   ├── ansicht         GET Liste, Konto und Kennzahlen: BankkontoAnsicht, Controller, Antworten, Vornamen
  │   │                   der Inhaber
  │   ├── bearbeitung     POST, PUT, DELETE und Bankauswahl: BankkontoService, Controller, Anfragen
  │   ├── inhalt          was Buchungen und Importe am Konto ändern (Kontoinhalt), Schnittstellen dafür
  │   ├── kennzahlen      Kennzahlen über alle Konten (Finanzuebersicht) und Umrechnung, ohne Spring
  │   └── iban            Iban (Feldregel), Ibans
  ├── buchung             Buchung, Repositories, Auswertung für das Konto, Übernahme aus dem Import, Export
  │   ├── ansicht         GET Liste nach Monaten mit Summen und Suche (Buchungsliste)
  │   └── bearbeitung     erfassen, ändern, löschen, Löschvorschau
  ├── saldo               Saldo, Repository, Fassade Kontosalden (Salden lesen und ändern), Export
  ├── kontoimport         Kontoimport mit Dateien, Repositories, Verfall, Leseauftraege für den Job
  │   ├── ansicht         GET Import mit Fortschritt, Vorschau, Dubletten, Importe und Löschvorschau: Services,
  │   │                   Controller, Antworten
  │   ├── bearbeitung     anlegen, Dateien hochladen und entfernen, lesen, entscheiden, übernehmen, verwerfen
  │   ├── vorschau        Vorschau und Übernahmeplan berechnen, Dubletten suchen (Vorschauberechnung), ohne Spring
  │   ├── auszug          gelesene Auszüge
  │   └── lesen           Job und Anbindung der Bibliothek
  └── berechnung          Kontostand, Zeiträume und abgedeckte Monate ohne Spring
  ```

  Weitere Richtungen: `finanzen.bankkonto.ansicht` und `finanzen.bankkonto.bearbeitung` → `inhalt`/`iban`;
  `finanzen.bankkonto.ansicht` → `finanzen.bankkonto.kennzahlen` → `inhalt`, `berechnung`;
  `buchung` und `kontoimport` nutzen `bankkonto` über `Bankkonten` und setzen die Schnittstellen in `inhalt` um;
  `buchung` und `kontoimport` nutzen `saldo` über `Kontosalden`, `finanzen.kontoimport.auszug` setzt
  `finanzen.saldo.Auszugsabfrage` um; `saldo` kennt weder `buchung` noch `kontoimport`;
  `finanzen.kontoimport.lesen` → `kontoimport` und `finanzen.kontoimport.auszug`, die beiden kennen sich nicht
  (gelöscht wird per Kaskade in der Datenbank); `finanzen.kontoimport.ansicht` und `finanzen.kontoimport.bearbeitung`
  → `finanzen.kontoimport.vorschau`, die keines der beiden kennt.
- Teile eines Aggregats (z.&nbsp;B. `VertragPreis` in `vertrag_preis`) bleiben im Paket der Entity, weil
  sie nur über sie geladen und geändert werden; eigene Pakete hießen, ihre Felder `public` zu machen. Getter, die
  `ansicht` für Antworten braucht, und ändernde Methoden, die `bearbeitung` aufruft, sind `public`. Ein Teil, den
  eine Antwort liest, ist `public`, als Record samt Konstruktor (Java verlangt das); gebaut wird er trotzdem nur im
  Kern.
- Braucht ein anderes Modul etwas, liegt es im Wurzelpaket (Service-Fassade, Ereignisse). Ist das
  nicht sinnvoll, ein Unterpaket mit `@NamedInterface` freigeben.
- Kleine Module ohne Themen (wie `haushalt`) liegen flach im Wurzelpaket.

### Neues Fachmodul anlegen

Schritte für ein neues Fachmodul (als Nächstes `versorgung`, `portfolio`); die Regeln stehen jeweils im
verlinkten Abschnitt.

1. Die Begriffe des Moduls ins [Glossar](glossar.md) eintragen und Klassen, Endpunkte und Tabellen danach benennen
   ([Namen und Sprache](#namen-und-sprache)).
2. Das Modul als Paket mit `package-info.java` anlegen (`@ApplicationModule`, Javadoc mit der öffentlichen API) und
   seine Komponente mit API-Pfad in `shared.Komponente` eintragen; beides gibt es für die geplanten Module schon
   ([Module](#module)). Controller liegen nur unter dem API-Pfad ([Zugriffsschutz in Modulen](#zugriffsschutz-in-modulen))
   und tragen `@Tag` ([OpenAPI-Beschreibung](#openapi-beschreibung)).
3. Innen nach Themen in Unterpakete teilen, die öffentliche API liegt im Wurzelpaket
   ([Aufbau eines Fachmoduls](#aufbau-eines-fachmoduls)).
4. Entities erben von `FachEntity` ([Fachendpunkte und Fach-Entities](#fachendpunkte-und-fach-entities),
   [Trennung der Haushalte](#trennung-der-haushalte)), dazu eine Migration
   `V<n>__<modul>_<beschreibung>.sql` mit dem Tabellenpräfix des Moduls, das Präfix in `MODUL_JE_PRAEFIX` von
   `DatenmodellExportTests` ([Datenbank](#datenbank)) und die [Regeln in der Datenbank](#regeln-in-der-datenbank).
5. Ein Listener auf `HaushaltGeloescht` löscht die Daten des Moduls mit dem Haushalt, mit Modultest nach dem Muster
   `HaushaltLoeschungTests`; fehlt er, scheitert `HaushaltstrennungArchitekturTests`
   ([Ereignisse zwischen Modulen](#ereignisse-zwischen-modulen)).
6. Eine `Exportquelle` liefert die Daten des Moduls für den Datenexport; fehlt sie, scheitert
   `HaushaltstrennungArchitekturTests` ([Datenexport](#datenexport)).
7. Den Pflicht-Test „fremder Haushalt → 404“ schreiben ([Trennung der Haushalte](#trennung-der-haushalte)).
8. Vorhandene Fehlercodes wiederverwenden, eigene mit `@Fehlerantwort` am Endpunkt ([Fehler im Code](#fehler-im-code)).
9. Die Endpunkte in `docs/api/<modul>.md` mit einer Tabelle „Fehlercodes“ beschreiben, das Dokument in die Tabelle
   der Fachmodule am Anfang von [`api.md`](api.md) und die Endpunkte in die Tabelle [Endpunkte](api.md#endpunkte)
   eintragen ([Fachendpunkte](api.md#fachendpunkte)).
10. Die erzeugte Doku (Moduldiagramm, `docs/module`, `docs/openapi.json`, `docs/datenmodell.md`) neu erzeugen und
   committen; `scripts/alles-pruefen.sh` prüft das ([Skripte für den Ablauf](#skripte-für-den-ablauf)).
11. Die Konten in `scripts/testdaten.py` um Daten des Moduls ergänzen, wenn es Fälle gibt, die man von Hand prüfen
    will ([Testkonten](#testkonten)).
12. Für jede Architekturentscheidung einen neuen Eintrag unter [`docs/entscheidungen/`](entscheidungen/README.md)
    anlegen.

### Ereignisse zwischen Modulen

Muss ein Modul andere über etwas informieren, ohne von ihnen abzuhängen, veröffentlicht es ein Application Event
(`ApplicationEventPublisher`); die anderen hören darauf ([ADR 0028](entscheidungen/0028-ereignisse-synchron.md)).
Beispiel: `haushalt` veröffentlicht `HaushaltGeloescht`, wenn das letzte Mitglied sein Konto löscht, und jedes
Fachmodul löscht darauf die Daten des Haushalts (`vertraege.vertrag.HaushaltLoeschung`). Beim Anlegen veröffentlicht es
`HaushaltAngelegt`; darauf richtet ein Modul ein, was jeder Haushalt von Anfang an hat (`kategorien.KatalogAnlage`:
die Standardkategorien); dass jedes Modul mit
Haushaltsdaten einen solchen Listener hat, prüft `HaushaltstrennungArchitekturTests`. Bleibt der Haushalt mit anderen
Mitgliedern, veröffentlicht es stattdessen `MitgliedEntfernt`; darauf löscht ein Modul die Daten, die dem Mitglied
gehören (`finanzen.bankkonto.BankkontenLoeschung`: die Bankkonten, deren Inhaber es ist).

- **Synchron in der Transaktion des Auslösers:** Listener mit `@EventListener`, ohne eigene Transaktion, ohne
  `@Async`, ohne `@TransactionalEventListener` oder `@ApplicationModuleListener`. Scheitert ein Listener, wird alles
  zurückgerollt und der Aufrufer bekommt den Fehler. Es gibt keine Event Publication Registry.
- **Ereignistypen** liegen im Wurzelpaket des veröffentlichenden Moduls (öffentliche API), als `record` mit
  Partizip-Namen (`HaushaltGeloescht`). Sie tragen nur IDs (z.&nbsp;B. `haushaltId`), keine Entities und keine
  personenbezogenen Daten.
- **Listener** liegen im Unterpaket des Themas, das reagiert, und sind package-private. Die Abhängigkeit zeigt vom
  hörenden zum veröffentlichenden Modul (`vertraege` → `haushalt`), Zyklen sind wie sonst verboten.
- **Haushalt im Listener:** Im Request gilt schon der Haushalt des angemeldeten Nutzers, weil die Session mit der
  Transaktion des Auslösers geöffnet wurde; `HaushaltKontext.fuer(...)` ist nicht nötig. Trotzdem die ID aus dem
  Ereignis verwenden (Massenlöschen mit ausdrücklicher Bedingung, Tabellen mit gemischten Zeilen).
- **Test:** Der Listener im Modultest des hörenden Moduls (Ereignis in einer Transaktion in
  `HaushaltKontext.fuer(...)` veröffentlichen, wie `HaushaltLoeschungTests`), das Veröffentlichen im Modultest des
  Auslösers mit `AssertablePublishedEvents` (`HaushaltTests`), der ganze Ablauf mit Rollback im Integrationstest
  (`KontoLoeschungControllerTests`).

## Zugriffsschutz in Modulen

- `SecurityConfig` (Modul `anmeldung`) ordnet die API-Pfade der Fachmodule ihren Komponenten zu (Tabelle in der
  [API](api.md#komponenten)) und prüft sie bei jeder Anfrage über `KomponentenAbfrage`
  (implementiert im Modul `haushalt`), sodass eine Änderung ab der nächsten Anfrage greift. **Neue Endpunkte eines Fachmoduls müssen unter dessen
  API-Pfad liegen**; ein Endpunkt außerhalb ist für jeden angemeldeten Nutzer erreichbar.
- Die Nutzer-ID im Code ist immer die Keycloak-ID (Claim `sub`), als `UUID` ermittelt über
  `AngemeldeterNutzer.id(...)`; Name und E-Mail über `AngemeldeterNutzer.claims(...)` aus dem
  Token der Anmeldung, nicht aus Keycloak. Controller bekommen die ID als Parameter `@NutzerId UUID nutzerId`
  (`shared.security`): Ohne gültiges `sub` antwortet die Anfrage mit 401 `NICHT_ANGEMELDET`, bevor der Controller
  läuft; in der OpenAPI-Beschreibung erscheint der Parameter nicht.
- Keycloak-Rollen werden derzeit nicht ausgewertet. Werden sie später gebraucht (z.&nbsp;B. für einen
  Admin-Bereich), steht in `SecurityConfig`, wie sie übernommen werden.

## Anmeldung und Keycloak im Code

Den Ablauf für die SPA beschreibt die [API](api.md#anmeldung-und-zugriffsschutz), die Gründe stehen in
[ADR 0002](entscheidungen/0002-anmeldung-ueber-backend.md), [0009](entscheidungen/0009-nur-session-anmeldung.md) und
[0029](entscheidungen/0029-restzeit-der-sitzung-als-header.md). Im Modul `anmeldung` liegen:

- **`sitzung`:** `SecurityConfig` (eine Filterkette für die Anwendung, eine zustandslose für `/actuator/**`),
  `Sitzungsanmeldung` (implementiert `Anmeldung`), `KeycloakSitzung` (Refresh Token in der HTTP-Session),
  `SitzungErneuernFilter` (erneuert die Tokens, wenn das Access Token abläuft, und beendet die Session, wenn Keycloak
  ablehnt), `SitzungRestzeitFilter` (Header `Sitzung-Rest`/`Sitzung-Max-Rest`) und `SitzungsspeicherConfig`
  (Spring Session JDBC).
- **`keycloak`:** `KeycloakTokenClient` (Token-Endpunkt, Password Grant), `KeycloakAdminClient` (baut den Client der
  Admin API), `KeycloakIdentitaetsanbieter` (Konten), `KeycloakRealm` (*SSO Session Max* aus dem Realm),
  `KeycloakFehlerBehandlung` und `KeycloakConfig` (u.&nbsp;a. der Health-Indikator `keycloak`).

Dabei gilt:

- **Die Session lesen heißt sie verlängern:** Jedes `getSession` verlängert die Session, auch mit `false`. Kein
  Endpunkt darf die Session also nur lesen. `/actuator/**` fasst sie nicht an (eigene Kette, Flash-Attribute und
  `ServletRequestHandledEvent` sind aus); das prüft `SitzungControllerTests`.
- **Aufrufe an Keycloak** laufen über das `ClientHttpRequestFactory`-Bean von Boot (Timeouts
  `spring.http.clients.*`, siehe [Betrieb](betrieb.md#konfiguration)), auch die Clients, die Spring Security selbst
  baut (Schlüssel des Realms, Token des Service Accounts). Jeder Aufruf steht in
  `KeycloakNichtErreichbarException.beiAufruf(...)`; `KeycloakFehlerBehandlung` beantwortet die Exception vor
  `FehlerBehandlung` mit 503 `KEYCLOAK_NICHT_ERREICHBAR` (Konstante `KeycloakNichtErreichbarException.CODE`), statt
  dass die Anfrage hängt oder mit 500 endet. Endpunkte, die das liefern können, tragen dafür `@Fehlerantwort`
  ([OpenAPI-Beschreibung](#openapi-beschreibung)).
- **Konto löschen** (`nutzer.konto.KontoLoeschungService`, Reihenfolge siehe [Betrieb](betrieb.md#konto-löschen)):
  das Passwort prüft `Anmeldung.passwortPruefen`, die Session beendet `Anmeldung.beenden`.

## Haushalte

Fachdaten gehören einem **Haushalt** (Modul `haushalt`), nicht einem einzelnen Nutzer. Ein
Haushaltsbuch kann so von mehreren Nutzern gemeinsam geführt werden.

- Tabellen `haushalt`, `haushalt_mitglied` und `haushalt_komponente` ([Datenmodell](datenmodell.md)). Vorerst
  gehört ein Nutzer zu genau einem Haushalt (Unique auf `nutzer_id`); das Schema erlaubt mehrere Mitglieder je
  Haushalt.
- Der Nutzer richtet seinen Haushalt nach der Registrierung selbst ein (`POST /api/haushalt`, ADR 0032): mit ihm als
  einzigem Mitglied, Währung und gewählten Komponenten. Bis dahin ist er angemeldet, aber ohne Haushalt. Gebuchte
  Komponenten gelten für den ganzen Haushalt.
- **Fachtabellen speichern `haushalt_id` (UUID), nicht `nutzer_id`**, ohne Fremdschlüssel über
  Modulgrenzen. Daten eines fremden Haushalts liefern **404**, nicht 403, damit keine Rückschlüsse
  auf fremde Daten möglich sind.

### Trennung der Haushalte

Fach-Entities erben von `shared.fachdaten.FachEntity`; deren `haushalt_id` ist eine
Hibernate-`@TenantId`. Hibernate filtert damit **jede** Abfrage (Repository-Methoden, JPQL,
Criteria, `findById`, `deleteById`, Massenlöschen per JPQL) auf den aktuellen Haushalt und setzt
`haushalt_id` beim Anlegen selbst. Fachmodule filtern also nicht selbst; eine fremde ID ist
schlicht „nicht gefunden“ (404).

- **Aktueller Haushalt** (`HaushaltKontext`): im Request der Haushalt des angemeldeten Nutzers (`HaushaltAbfrage`).
  Seine Währung, die Zielwährung von Summen, liefert `HaushaltKontext.waehrung()`. Eine Anfrage liest ID, Währung und
  Komponenten des Haushalts nur einmal: `haushalt.HaushaltStandAbfrage` implementiert `HaushaltAbfrage` und
  `KomponentenAbfrage`, liest per JDBC (Hibernate fragt beim Öffnen jeder Session) und merkt sich das Ergebnis je
  Anfrage und Nutzer; ohne Request nicht. Ändert eine Anfrage den Haushalt, verwirft `HaushaltService` das Gemerkte.
- **Ohne Request** ([Jobs](#jobs)) gilt `HaushaltKontext.fuer(haushaltId, () -> …)`;
  die Transaktion muss darin beginnen, weil Hibernate den Haushalt beim Öffnen der Session liest. Die
  Einstiegsmethode trägt deshalb kein `@Transactional` (auch kein `@ApplicationModuleListener`, das
  eines mitbringt); die Transaktion startet ein `TransactionTemplate` oder ein `@Transactional`-Service
  innerhalb von `fuer(...)`:

  ```java
  HaushaltKontext.fuer(haushaltId, () -> transaktion.execute(status -> {
      repository.deleteAllInBatch();
      return null;
  }));
  ```

  Andersherum gilt still der Haushalt der schon offenen Session (ohne Request `KEIN_HAUSHALT`):
  Lesen liefert nichts, auch Massenlöschen trifft nichts. `fuer(...)` warnt dann im Log mit der
  Aufrufstelle. Beispiel und Falle in `HaushaltTrennungTests`.
  `fuer(...)` dürfen nur Klassen mit `@WechseltHaushalt("Begründung")` aufrufen (z.&nbsp;B. ein Job oder der
  Service, an den er delegiert), Tests frei. Listener brauchen es nicht: Sie laufen synchron im Request
  ([ADR 0028](entscheidungen/0028-ereignisse-synchron.md)).
- **Ohne Haushalt**: Platzhalter `HaushaltKontext.KEIN_HAUSHALT`, weil Hibernate für jede Session
  einen Wert verlangt. Abfragen auf Fachdaten liefern dann nichts; Speichern schlägt fehl. Das
  betrifft anonyme Requests, angemeldete Nutzer, die ihren Haushalt noch nicht eingerichtet haben, und Code ohne
  Request und ohne `fuer(...)`.
- **Kindtabellen** einer Fach-Entity (`@ElementCollection`, z.&nbsp;B. `vertrag_preis`, `vertrag_einmalkosten`, `vertrag_unterbrechung`) haben keine eigene
  `haushalt_id`: Hibernate lädt sie nur über ihre Entity, die schon gefiltert ist. Native SQL auf ihnen muss
  über die Tabelle der Entity einschränken. Gelöscht werden sie mit der Entity per Kaskade (siehe
  [Regeln in der Datenbank](#regeln-in-der-datenbank)).
- **Nicht gefiltert:** native SQL-Abfragen und Tabellen ohne `FachEntity`. Tabellen mit gemischten
  Zeilen (Daten für alle Haushalte mit `haushalt_id IS NULL` neben denen eines Haushalts) nutzen
  kein `@TenantId` und filtern selbst mit `HaushaltKontext.id()`; ihre Entity trägt
  `@OhneHaushaltstrennung("Begründung")`. Heute gibt es keine: Was jeder Haushalt braucht, bekommt er als eigene Kopie
  (Standardkategorien, [ADR 0057](entscheidungen/0057-ein-kategorienkatalog-je-haushalt.md)).
- **Beim Anlegen des Haushalts** kennt die Session der Anfrage ihn noch nicht als `@TenantId`. Wer auf
  `haushalt.HaushaltAngelegt` Daten anlegt, schreibt sie deshalb per JDBC mit ausdrücklicher `haushalt_id`, in derselben
  Transaktion (`kategorien.KatalogAnlage`).
- **Architekturtest:** `HaushaltstrennungArchitekturTests` lässt den Build scheitern, wenn eine Entity mit eigener
  `haushalt_id` weder von `FachEntity` erbt noch `@OhneHaushaltstrennung` trägt, eine `FachEntity` selbst
  `haushalt_id` oder `@TenantId` deklariert, eine Klasse ohne `@WechseltHaushalt` `HaushaltKontext.fuer` aufruft
  oder eine Tabelle mit `haushalt_id` im Flyway-Schema zu keiner solchen Entity gehört. Ausgenommen sind nur die
  Tabellen, in denen `haushalt_id` den Besitzer meint (`haushalt_mitglied`, `haushalt_komponente`). Außerdem
  scheitert er, wenn ein Modul mit solchen Entities keinen `@EventListener` für `HaushaltGeloescht`
  ([Ereignisse zwischen Modulen](#ereignisse-zwischen-modulen)) oder keine `Exportquelle` hat
  ([Datenexport](#datenexport)).
- **Pflicht-Test je Fachmodul:** Daten als Haushalt A anlegen, als Haushalt B abrufen, ändern und
  löschen → 404. Testbaustein: `TestHaushalt.anlegen(haushaltService, …)` mit `anmeldung()`.

Weitere Mitglieder einladen:
[#15](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/15).

## Fachendpunkte und Fach-Entities

Das Format der Endpunkte für die SPA steht in der [API](api.md#fachendpunkte). Im Code gilt:

- **DTOs:** Controller nehmen und liefern Records (z.&nbsp;B. `VertragAnfrage`, `VertragAntwort`), nie
  Entities. So gelangen interne Felder (`haushalt_id`, Audit-Spalten) nicht in die API, und
  berechnete Felder haben einen Platz. Je Fachobjekt: `<Objekt>Anfrage` zum Anlegen,
  `<Objekt>Aenderung` zum Ändern (dieselben Felder plus `@NotNull Long version`, damit `version` in der
  OpenAPI Pflicht ist und beim Anlegen fehlt) und `<Objekt>Antwort`. Ein gemeinsames Interface (z.&nbsp;B.
  `Vertragsangaben`) lässt Entity und klassenweite Validatoren mit beiden arbeiten; ein Test hält die
  beiden Feldlisten gleich (`VertragAnfragenTests`). Eine Vorschau ohne Speichern (z.&nbsp;B.
  `VertragVorschauAnfrage`) nimmt nur die Felder der Berechnung, über ein kleineres Interface
  (`Berechnungsangaben`), das auch die Bereinigung vor der Berechnung enthält; so rechnen Vorschau und
  gespeicherter Vertrag gleich. Ihre Prüfungen gleichen denen beim Anlegen, nur ohne `NotNull` (Test wie oben).
- **Bedeutung der Felder** steht nur in der Doku des Endpunkts, für die SPA wie für den Code: im Dokument des Moduls
  unter [`api/`](api/vertraege.md), bei Modulen ohne eigenes Dokument (`haushalt`, `nutzer`) in [`api.md`](api.md).
  Das Javadoc eines DTOs verweist auf den Abschnitt dort (z.&nbsp;B. `docs/api/vertraege.md`, Abschnitt „Preise“;
  Abschnittsname statt Anker, der bricht beim Umbenennen still) und sagt nur, was für den Code gilt: warum ein Feld
  Pflicht ist (`einmalkosten`, damit ein `PUT` ohne das Feld nichts löscht), welche Klasse eine Regel prüft, warum es
  ein eigenes Schema gibt. Ändert sich die Bedeutung, ändert sich nur die Doku.
- **Texte** bereinigt `shared.eingabe.Textbereinigung` zentral beim Lesen des JSON
  ([API](api.md#texte)); Pflichttexte brauchen `@NotNull`, kein `@NotBlank`, und der Code trimmt nicht selbst.
  Muss ein Text unverändert bleiben (Passwort), bekommt er `@Unbereinigt` und als Pflichtfeld `@NotEmpty`, weil
  leer dort nicht zu `null` wird. Eine Feldregel für Strings, die keine Texte sind, trägt `@Unbereinigt` selbst
  (`shared.zeit.Datum`, `shared.dezimal.Dezimalzahl`).
- **Request-Bodys** liest Jackson streng (`shared.eingabe.EingabeConfig`,
  [Was die API annimmt](api.md#was-die-api-annimmt)): Falscher JSON-Typ und unbekannte Felder sind
  `ANFRAGE_UNGUELTIG`. Ein Request-DTO hat deshalb nur Felder, die die SPA schickt; Werte, die als falscher Typ ein
  Feldfehler sein sollen (Datum, Dezimalwert, Währung), sind ein `String` mit Feldregel.
- **Fach-Entities** erben von `shared.fachdaten.FachEntity`: UUID, Haushalt (siehe
  [Trennung der Haushalte](#trennung-der-haushalte)), `@Version` und Audit-Spalten (Spalten siehe
  [Datenbank](#datenbank)). ID, Version, Audit-Spalten und `versionPruefen` stammen aus
  `shared.fachdaten.VersionierteEntity`; davon erben auch änderbare Objekte außerhalb der Fachdaten wie der
  `Haushalt` (ohne Haushaltstrennung und Aggregatregeln).
- **Methodennamen der Entities:**
  - **Lesen:** `get…`/`is…` liefern nur gespeicherte Werte, Listen und Mengen als unveränderliche Kopie, bei Bedarf
    sortiert (`getPreise()`, `isKuendbar()`). Methoden ohne Präfix mit einem Substantiv als Namen bauen daraus ein
    abgeleitetes Objekt, meist für die Berechnung (`daten()`, `preisliste()`, `anteil()`).
  - **Ändern und Prüfen:** Es gibt keine JavaBean-Setter. Änderungen laufen über fachliche Methoden, die die Regeln
    und die Version beachten. Sie heißen nach dem Muster Objekt + Infinitiv (`waehrungSetzen`, `mitgliedEntfernen`,
    `versionPruefen`, `regelnPruefen`). Betrifft eine Methode das ganze Objekt, heißt sie nur nach dem Verb
    (`setzen`, `wiederaufnehmen`).
  - **Parameter:** Braucht eine fachliche Methode viele Angaben, fasst ein kleiner Record im Paket der Entity sie
    zusammen. Das DTO wird dafür nicht verwendet, weil es Version und Validierung mitbringt. Beispiel:
    `Wiederaufnahme` für `Vertrag.wiederaufnehmen`. Was der Service selbst ermittelt, bleibt ein eigener Parameter.
- **Version:** DTOs liefern `version` aus. Beim `PUT` ruft der Service
  `entity.versionPruefen(dto.version())`, bevor er Felder ändert, beim `DELETE` mit dem Parameter
  `@RequestParam long version`, bevor er löscht (erst `findById`, dann `delete`, damit Unbekanntes 404 ergibt); eine veraltete Version wirft
  `KonfliktException` (409 `KONFLIKT`). Gleichzeitige Speichervorgänge bildet die
  Fehlerbehandlung ebenfalls auf 409 ab. Hibernate erhöht die Version erst beim Schreiben, daher
  vor dem Bauen der Antwort `repository.flush()`, sonst liefert sie die alte Version und das nächste
  `PUT` ergibt 409 ([ADR 0012](entscheidungen/0012-konflikterkennung-per-version.md)).
- **Keycloak und EZB nach der Transaktion:** Braucht eine Antwort Vornamen aus Keycloak oder Wechselkurse
  (`shared.wechselkurse.Wechselkurse` fragt bei leerem Cache die EZB), fragt der Service sie erst nach der
  Transaktion. Sonst hält jede Anfrage, die auf den Dienst wartet, eine Verbindung aus dem Pool, beim Ändern auch die
  Sperre der Zeile. Die Methode, die der Controller aufruft, trägt dafür kein `@Transactional`: Ein
  `TransactionTemplate` (zum Ansehen mit `setReadOnly(true)`) liest alles aus der Datenbank in einen Record, danach
  entsteht ohne Transaktion die Antwort. Ein `@Transactional` an einer Methode derselben Bean wirkt beim Aufruf
  von innen nicht, weil er am Proxy vorbeigeht. Beispiele: `finanzen.bankkonto.ansicht.BankkontoAnsicht`,
  `finanzen.bankkonto.bearbeitung.BankkontoService` (`aendern`) und
  `vertraege.vertrag.ansicht.VertragAnsicht` (`uebersicht`); den Test mit einem Mock, der sich die offene
  Transaktion merkt, zeigt `BankkontoControllerTests`.
- **Paging** über `Pageable` und `Page`; die Serialisierung als stabiles DTO stellt `FachdatenConfig` ein. Listen mit
  Summen je Monat kommen stattdessen monatsweise (`finanzen.buchung.ansicht.Buchungsliste`,
  [ADR 0056](entscheidungen/0056-buchungen-monatsweise-abrufen.md)).

### OpenAPI-Beschreibung

springdoc erzeugt die Beschreibung aus den Controllern; `OpenApiExportTests` schreibt sie nach
[`docs/openapi.json`](openapi.json). Die Datei ist eingecheckt wie `docs/module`: Ändert sich die API,
gehört sie mit in den Commit, und die GitHub Action schlägt fehl, wenn sie nicht dem Build entspricht
([ADR 0013](entscheidungen/0013-openapi-als-vertrag-mit-der-spa.md)).

- **Automatisch** (`shared.openapi`, registriert von `OpenApiConfig`): Anmeldung (`Anmeldebeschreibung`: Session-Cookie,
  bei schreibenden Anfragen zusätzlich der CSRF-Header) und die Fehlerantworten (`Fehlerantworten`): je Status alle möglichen Codes in der Beschreibung und
  als `enum` von `code` (Schema `allOf` aus `Problem` und dem `enum`). Die allgemeinen Codes leitet `Fehlerantworten`
  ab: 400 `VALIDIERUNG` bei Request-Body, `ANFRAGE_UNGUELTIG` bei Body oder Parametern, 401 bei geschützten
  Endpunkten, 403 `KEIN_ZUGRIFF` unter den Pfaden der Komponenten (`Komponente.apiPfad()`), `CSRF_TOKEN_UNGUELTIG` bei
  schreibenden, 404 bei Pfaden mit ID, 409 `KONFLIKT` bei `version` im Body oder als Parameter, 500 überall. Dafür
  keine Annotationen, auch kein `@ApiResponse`.
- **`null`:** Jedes Feld eines DTOs, das `null` sein kann, bekommt JSpecify-`@Nullable` (direkt vor dem
  Typ, in Anfragen und Antworten). Fehlt es, ist das Feld nie `null`; springdoc beschreibt die Felder
  entsprechend. In Erfolgsantworten ist zusätzlich jedes Feld Pflicht (`Schemaregeln`), weil das Backend
  auch `null`-Felder ausliefert. `OpenApiExportTests` prüft das und schlägt bei einem vergessenen
  `@Nullable` fehl, soweit ein Testfall das Feld als `null` liefert.
- **Feldregeln** beschreibt `shared.openapi.Regelbeschreibung` automatisch: jede Bean-Validation-Regel eines Felds als
  `x-regeln` mit denselben `parameter`n wie im Feldfehler (`shared.fehler.Regelparameter`), bereinigte Texte
  (`String` ohne `@Unbereinigt`) als `x-bereinigt`, nur in Schemas von Anfragen, `@Unbereinigt` als `x-unbereinigt`
  ([Feldregeln in api.md](api.md#feldregeln)). Eine eigene Regel gibt ihre festen Werte als
  Attribute mit Standardwert an (z.&nbsp;B. `von`/`bis` bei `PlausiblesDatum`), damit sie als `parameter` erscheinen;
  bei eigenen Regeln zählen alle Attribute, bei denen von Bean Validation nur die gesetzten.
  `OpenApiExportTests` prüft für alle Anfragen der Controller, dass jede Regel beschrieben ist.
- **Enums** werden automatisch eigene Schemas, ohne Annotationen; der Enum-Name wird wie ein DTO-Name zum
  Schemanamen.
- **Je Controller:** `@Tag(name = "…")` mit dem Namen des Fachmoduls (z.&nbsp;B. `Verträge`), damit erzeugte
  Clients sinnvoll gruppiert sind. Öffentliche Endpunkte zusätzlich `@SecurityRequirements` ohne
  Inhalt.
- **`POST` mit `ResponseEntity.created(...)`:** zusätzlich `@ResponseStatus(HttpStatus.CREATED)` an die
  Methode, sonst steht in der Beschreibung 200 statt 201.
- **DTO-Namen** werden zu Schemanamen, ohne Paket: in der ganzen Anwendung eindeutig wählen
  (`VertragPreisAntwort`, nicht `PreisAntwort`), sonst überschreibt ein Schema still das andere.
- **Methodennamen** der Controller werden zur `operationId` (z.&nbsp;B. `vertragAnlegen`) und damit zu
  Funktionsnamen in erzeugten Clients: sprechend und in der ganzen Anwendung eindeutig wählen.
- **Eigene Fehler eines Endpunkts** (alles, was nicht abgeleitet wird: Codes aus einem `@ExceptionHandler` des
  Controllers, `KEYCLOAK_NICHT_ERREICHBAR`, `NICHT_GEFUNDEN` ohne ID im Pfad) bekommen `@Fehlerantwort(status, code)`
  an der Controller-Methode, wiederholbar
  ([ADR 0027](entscheidungen/0027-fehlercodes-in-der-openapi.md)). `code` ist eine Konstante, die auch der Handler
  verwendet (z.&nbsp;B. `RegistrierungController.EMAIL_BEREITS_VERGEBEN`, allgemeine aus `Probleme`). Die
  Annotation sagt nur, dass der Code vorkommen kann; dass der Handler ihn liefert, prüft der Test des Controllers.
  Feldcodes in `felder` (`Unbekannt`, Aggregatregeln) stehen nicht dort, sondern beim Endpunkt in der Doku.
- **Bedeutung der Codes** steht nur in [`api.md`](api.md#fehlerantworten) bzw. im Dokument des Fachmoduls unter
  [`api/`](api/vertraege.md#fehlercodes). `OpenApiExportTests` prüft, dass jeder Code aus `openapi.json` dort
  vorkommt.

## Fehler im Code

Das Format für die SPA steht unter [Fehlerantworten](api.md#fehlerantworten).

- Allgemeine Fehler beantwortet `shared.fehler.FehlerBehandlung` zentral (Validierung, Fehler von
  Spring MVC, 401/403 der Security-Filterkette, unerwartete Fehler). Module werfen dafür
  z.&nbsp;B. `NichtGefundenException` oder `KonfliktException`.
- Modulspezifische Fehler beantworten die Controller des Moduls per `@ExceptionHandler` mit
  `Probleme.problem(status, code, detail)` und einem eigenen Code (`GROSSBUCHSTABEN_MIT_UNTERSTRICH`,
  deutsch) als Konstante im Controller; die Endpunkte, die ihn liefern, tragen `@Fehlerantwort` mit derselben
  Konstante (siehe [OpenAPI-Beschreibung](#openapi-beschreibung)). Neue Codes gehören in die Tabelle der [API](api.md#fehlerantworten), die eines Fachmoduls in die
  Tabelle „Fehlercodes“ seines Dokuments unter `docs/api/` (z.&nbsp;B. [Verträge](api/vertraege.md#fehlercodes)), und
  zum Endpunkt.
- **Fachliche Prüfungen im Service**, die Bean Validation nicht leisten kann (z.&nbsp;B. unbekannte
  oder fremde Kategorie), werfen `shared.fehler.UngueltigeEingabeException(feld, code, detail)`. Die
  Antwort hat dasselbe Format wie bei `@Valid`; `code` ist ein Name in PascalCase (`Unbekannt`).
- **Ein Code, eine Bedeutung:** Die SPA übersetzt `code` formularübergreifend. Ein Code (auch aus Bean Validation,
  einer Prüfung im Service oder einer Aggregatregel) steht app-weit für genau eine Regel mit denselben `parameter`n;
  vor einem neuen Code in [`api.md`](api.md#fehlerantworten) und den Dokumenten unter `docs/api/` nachsehen, ob es
  ihn schon gibt. Gleiche Bedeutung:
  denselben Code wiederverwenden, auch modulübergreifend. Andere Bedeutung: neuer Name, keine Modul-Präfixe.
- **Regeln über mehrere Felder** sind Aggregatregeln, siehe [Aggregatregeln](#aggregatregeln), keine
  Klassen-Constraints an Anfragen. Anfragen tragen nur Regeln für einzelne Felder.
- **Feldregeln an einer Stelle:** Prüfen mehrere Anfragen dasselbe Feld (z.&nbsp;B. Anlegen, Ändern, Vorschau und
  Wiederaufnahme eines Vertrags), steht jede Grenze nur einmal. Mehrere Regeln eines Felds werden eine
  zusammengesetzte Regel: eine Constraint-Annotation mit `@Constraint(validatedBy = {})`, die die einzelnen Regeln
  trägt (`shared.geld.Preisbetrag`, `vertraege.vertrag.regeln.Anteil`); eine einzelne Länge eine Konstante
  (`@Size(max = Feldlaengen.ANBIETER)`). Ohne `@ReportAsSingleViolation`: So melden Feldfehler und `x-regeln` weiter
  die einzelnen Regeln (`Dezimalzahl`, `Positive`, `Digits`) mit ihren `parameter`n, und die SPA braucht keine neuen Codes
  (`Regelparameter.einzelregeln`; `minimum` u.&nbsp;ä. setzt springdoc selbst). Pflicht (`@NotNull`) gehört nicht
  hinein, weil sie sich zwischen Speichern und Vorschau unterscheidet. Dass gemeinsame Felder gleich geprüft werden,
  hält ein Test fest (`VertragAnfragenTests`).
- **Verstöße, die nur die Datenbank bemerkt** ([Regeln in der Datenbank](#regeln-in-der-datenbank)):
  `FehlerBehandlung` macht aus einem verletzten `UNIQUE` **409** `KONFLIKT` (zwei haben gleichzeitig dasselbe angelegt).
  Jeder andere verletzte Constraint (`CHECK`, `NOT NULL`, Fremdschlüssel) heißt, dass die Regel in der Anwendung
  fehlt: **500** und ERROR mit dem Namen des Constraints. Dann die Regel in der Anwendung ergänzen.
- `detail` ist englisch und für Entwickler; Texte für Nutzer bildet die SPA aus `code`.

### Aggregatregeln

Wo welche Regel liegt, entscheidet [ADR 0024](entscheidungen/0024-validierung.md): ein Feld für sich an der Anfrage
(Bean Validation), mehrere Felder des Aggregats als Aggregatregel, alles mit Datenbank im Service. Aggregatregeln
prüft `FachEntity` vor jedem Schreiben (`@PrePersist`/`@PreUpdate`), gleich welcher Code speichert, auch wenn sich
nur eine `@ElementCollection` geändert hat.

Eine neue Regel anlegen:

1. **Regel in die Regelklasse des Aggregats**, Spring-frei, z.&nbsp;B. `Vertragsregeln` im Unterpaket `regeln` des
   Themas. Sie bekommt die Daten des Aggregats und liefert **alle** Verstöße als Liste von `shared.fehler.Verstoss`
   (Feldpfad, `code` in PascalCase, `parameter` für den Text der SPA), nicht nur den ersten. Pfade in Listen mit
   `Verstoss.pfad("preise", 2, "gueltigAb")`; ohne passendes Feld ist `feld` `null`.
2. **Das Entity überschreibt `regelverstoesse()`** und ruft die Regelklasse auf (einmal je Aggregat). Ein Verstoß
   wirft `UngueltigeEingabeException` mit allen Verstößen (400 `VALIDIERUNG`); nichts wird gespeichert.
3. **Pfade übersetzen**, wo die Anfrage anders aussieht als das Aggregat: Die Regel meldet Pfade im Aggregat
   (sortierte Liste, auch automatisch angelegte Einträge). Der Service, der speichert, ordnet sie der Anfrage zu,
   bei Listen über einen fachlichen Schlüssel (bei Preisen `gueltigAb`), nicht über den Index. Einträge, die nicht
   aus der Anfrage stammen, und Aktionen mit eigener Anfrage (z.&nbsp;B. Wiederaufnahme) hängen den Verstoß an das
   Feld, das ihn ausgelöst hat, sonst an keines.
4. **Vorschau:** Sie ruft dieselbe Regelklasse auf, ohne zu speichern, und antwortet ebenfalls mit 400.
5. **Code und Parameter** in die Tabelle des Endpunkts im Dokument des Moduls unter `docs/api/`; je Weg, der speichert, ein Test, der
   die Regel auslöst.

Was keine Aggregatregel ist:

- **Abhängig von „heute“:** Eine Regel prüft nur die Daten, sonst würden gespeicherte Daten allein durch Zeitablauf
  ungültig.
- **Vorbedingungen einer Aktion** (z.&nbsp;B. Wiederaufnahme erst nach dem Vertragsende, das von heute abhängt)
  gelten nicht für jeden gespeicherten Zustand. Sie prüft die Aktion bzw. ihr Service vorher.
- **Mit Datenbank** (z.&nbsp;B. Kategorie gehört zum Haushalt): `UngueltigeEingabeException` im Service.

Beim Speichern ist zu beachten:

- **Zeitpunkt:** Beim Anlegen fliegt der Fehler schon bei `save`, beim Ändern erst beim Flush. Services flushen ohnehin
  vor der Antwort ([Version](#fachendpunkte-und-fach-entities)). Ohne Flush scheitert erst der Commit, Spring
  verpackt die Exception in eine `TransactionSystemException`; `FehlerBehandlung` packt sie aus, die Antwort bleibt
  400.
- **Reihenfolge:** Erst die Feldregeln der Anfrage (Bean Validation), die Aggregatregeln nur bei sonst gültiger
  Anfrage. Eine Antwort enthält also entweder Feldfehler oder Regelverstöße.
- **Erst prüfen, dann ableiten:** Leitet das Entity beim Setzen etwas aus seinen Angaben ab (beim Vertrag die fälligen
  Stufen), ruft es vorher selbst `regelnPruefen()` auf, damit die Berechnung nie mit ungültigen Angaben rechnet.
- **Altdaten**, die eine neue Regel verletzen, lassen sich lesen. Beim nächsten Speichern fällt der Verstoß auf,
  auch wenn die Änderung ihn nicht verursacht hat; migriert wird nicht. Ändert ein Speichern nichts, schreibt
  Hibernate nicht und der Hook läuft nicht; der Vertrag prüft trotzdem, siehe vorige Zeile.
- Für künftige Jobs, die Aggregate ändern (bisher gibt es keine): **Jobs ohne Nutzer** überspringen ein ungültiges Aggregat: je Aggregat
  eine eigene Transaktion (nach einer Exception beim Flush ist die Hibernate-Session unbrauchbar),
  `UngueltigeEingabeException` fangen (beim Commit als Ursache einer `TransactionSystemException`), die ID des
  Aggregats mit den Pfaden und Codes protokollieren (keine Werte, siehe [Logs](#logs)) und nichts korrigieren.
- Beispiel und Tests: `AggregatregelnTests` mit dem Test-Aggregat `RegelTestdaten`; im Fachmodul `Vertragsregeln`
  (`VertragsregelnTests`), die Zuordnung der Pfade in `VertragRegelpfade` und je Weg, der speichert, ein Test in
  `VertragsregelnSpeichernTests`.

## Logs

- Logs enthalten keine personenbezogenen Daten: keine E-Mail-Adressen, Namen, Notizen oder
  Request-Bodies. Nutzer und Konten werden über ihre Keycloak-ID (`sub`) genannt; wer dahintersteht,
  lässt sich bei Bedarf in Keycloak nachsehen.
- Das gilt auch für Texte von Exceptions, die geloggt werden können: nur IDs und technische Angaben
  hineinschreiben. Wo ein Text Eingaben des Nutzers enthält (z.&nbsp;B. `EmailBereitsVergebenException`),
  geht er nur als `detail` an den Absender selbst, nicht ins Log.
- Trace-, Span- und Nutzer-ID stehen von selbst in jeder Logzeile einer Anfrage (MDC,
  [ADR 0054](entscheidungen/0054-trace-id-nach-w3c-trace-context.md)); die eigene Keycloak-ID gehört also nicht
  extra in die Meldung, die eines anderen Nutzers schon. Arbeit in einem eigenen Thread (Jobs) hat keine Anfrage
  und damit keine dieser IDs.
- Fehlermeldungen von PostgreSQL kommen ohne „Detail“ (`logServerErrorDetail: false` in `application.yml`): Dort
  stünden bei einem verletzten Constraint die Werte der Zeile.
- Was Keycloak, Reverse Proxy und nginx loggen und wie lange das aufbewahrt wird, ist Sache des
  Betriebs (#83). Welche personenbezogenen Daten wo liegen und wann sie gelöscht werden:
  [Personenbezogene Daten](betrieb.md#personenbezogene-daten).

## Mails

- Mails verschickt nur `shared.mail.Mailversand`: eine `Mail` mit Empfänger, Name der Vorlage, Sprache des Kontos als
  `Locale`, Werten und Anhängen ([ADR 0040](entscheidungen/0040-mailversand.md)).
- Jede Mail enthält HTML und dieselbe Nachricht als Text ([ADR 0042](entscheidungen/0042-mails-als-html.md)). Jede
  Vorlage hat einen Ordner `src/main/resources/mail/<vorlage>/` mit zwei Dateien je Sprache (`de`, `en`):
  `<sprache>.txt` (erste Zeile Betreff, Leerzeile, Text) und `<sprache>.html` (Inhalt der Karte, nach `<!-- fuss -->`
  der Satz darunter). Platzhalter heißen `{name}`, Werte werden im HTML maskiert. `MailvorlagenTests` prüft, dass es jede Vorlage
  in allen Sprachen gibt und Text und HTML denselben Wortlaut haben.
- Was alle Mails nutzen, liegt direkt in `mail/`: Kopf, Karte und Fuß in `rahmen.html`, das Logo in `logo.png`. Nur Tabellen und Inline-Styles verwenden und
  nichts von außen laden.
- Nicht in einer Transaktion senden: Der Aufruf wartet auf den Mailserver. Scheitert er, kommt
  `MailNichtVersendetException`; ob und wann wiederholt wird, entscheidet der Aufrufer.
- Empfänger, Werte und Inhalt gehören nicht ins Log ([Logs](#logs)).
- `MailversandTests` verschickt an Mailpit im Testcontainer, ohne eigenen Kontext der Anwendung.

## Jobs

Arbeit im Hintergrund macht ein `@Scheduled`-Job im Modul, dem sie gehört
([ADR 0041](entscheidungen/0041-datenexport-im-hintergrund.md)): `nutzer.export.DatenexportJob`,
`finanzen.kontoimport.lesen.Lesejob` (liest Kontoauszüge, [ADR 0048](entscheidungen/0048-fortschritt-des-kontoimports-abfragen.md))
und `finanzen.kontoimport.KontoimportVerfall` (löscht unbestätigte Importe nach 7 Tagen); eingeschaltet sind Jobs in
`ZeitConfig`.

- Was zu tun ist, steht in einer Tabelle, nicht im Speicher, damit es einen Neustart übersteht. Den Versuch zählen, bevor
  die Arbeit beginnt.
- Ein Job läuft ohne Request: kein angemeldeter Nutzer, der Haushalt nur über `HaushaltKontext.fuer(...)`
  ([Trennung der Haushalte](#trennung-der-haushalte)).
- Keycloak, Mailserver und lange Rechnungen (Kontoauszüge lesen) außerhalb von Transaktionen aufrufen; jeder Schritt
  am Auftrag ist eine eigene, kurze Transaktion mit gesperrter Zeile.
- Was an einer Eingabe scheitert, ist ein Ergebnis, kein Fehlversuch: Eine kaputte Datei bekommt ihren Grund, der
  Import läuft weiter. Auch Eingaben, an denen das Backend abstürzt, zählen je Eingabe (`KontoimportDatei.leseversuche`),
  damit eine einzelne den Auftrag nicht endlos aufhält.
- Alle Jobs teilen sich den Scheduler mit `spring.task.scheduling.pool.size` Threads (2), damit ein langer Lauf die
  anderen nicht aufhält. Arbeit, deren Dauer an einer fremden Eingabe hängt, bekommt zusätzlich einen eigenen Thread
  mit Zeitlimit: `finanzen.kontoimport.lesen.ZeitbegrenztesLesen` (`haushaltsbuch.kontoimport.lese-zeitlimit`). Ein
  Thread, der auf den Interrupt nicht reagiert, wird ersetzt; damit das nicht unbegrenzt Threads kostet, wartet der Job,
  solange zwei hängen.
- Der Zeitplan steht in `application.yml`. Die Test-Annotationen schalten ihn mit `-` ab, Tests rufen den Job direkt auf
  (`DatenexportJobTests`, `LesejobTests`). Das Zeitlimit prüft `ZeitbegrenztesLesenTests` ohne Spring, mit eigenen
  Lesern und kurzem Limit.

## Datenexport

Jedes Modul mit Haushaltsdaten liefert sie über eine `shared.export.Exportquelle` als `Exportdatei`en (z.&nbsp;B.
`vertraege.vertrag.VertragExport`); das Modul `nutzer` packt sie nur ein und kennt keine fremden Tabellen.

- Die Quelle bekommt den Haushalt und den Nutzer, der exportiert. Was er im Haushalt nicht sehen darf, fehlt: Private
  Bankkonten anderer Mitglieder liest `finanzen.bankkonto.BankkontoExport` deshalb nur über
  `finanzen.bankkonto.SichtbareBankkonten` ([ADR 0044](entscheidungen/0044-bankkonten-bank-und-sichtbarkeit.md)).

- Die Spalten sind fachlich gewählt und fest, kein Abbild der Tabelle. Neue Felder eines Fachobjekts auch hier ergänzen,
  neue Spalten hinten anfügen. Werden Spalten oder Dateien umbenannt oder entfernt, steigt die Formatversion in
  `src/main/resources/export/liesmich_<sprache>.txt`.
- Nicht in den Export gehören Audit-Spalten mit Keycloak-IDs, andere Mitglieder des Haushalts, berechnete und rein
  technische Werte, und Zwischenstände, die nach Tagen verfallen (offene Kontoimporte mit ihren Dateien) oder mit der
  nächsten Aktion ersetzt werden (der alte Stand beim gemeinsamen Zuordnen,
  [ADR 0059](entscheidungen/0059-gemeinsames-zuordnen-rueckgaengig-im-backend.md)).
- Beträge mit `Geld.fuerAusgabe` und daneben der Währung ausgeben; Teile eines Aggregats bekommen eine eigene Datei mit
  `<objekt>_id`.
- Datei- und Spaltennamen sind deutsch und app-weit eindeutig, die Beschreibung für `LIESMICH.txt` gibt es in allen
  Sprachen.

## Geldbeträge und Datum im Code

- Die Währung steht einmal am Fachobjekt (Feld `waehrung`, Enum `shared.geld.Waehrung`), nicht an jedem Betrag
  ([ADR 0030](entscheidungen/0030-waehrung-je-haushalt.md)); der Haushalt hat eine als Vorbelegung und Zielwährung.
  Beträge innerhalb eines Fachobjekts sind `BigDecimal`, in Entity und Response-DTO, eingegeben wie berechnet;
  Rechenhilfen in `shared.geld.Geld` (`normiert`, `gerundet`, `mal`, `geteilt`; die rundenden mit den
  Nachkommastellen der Währung, `Waehrung.nachkommastellen()`, 2 oder bei `ISK` 0). Records mit Beträgen normieren sie
  im Konstruktor (`Geld.normiert`), damit derselbe Betrag aus Anfrage und Datenbank gleich ist.
- In der API ist jeder Dezimalwert (Beträge, Prozente, Anteile) ein Dezimal-String
  ([ADR 0037](entscheidungen/0037-dezimalwerte-als-string.md)). **Request-DTOs** haben dafür ein `String`-Feld mit
  `@Preisbetrag` (Preise u.&nbsp;ä.: `Dezimalzahl`, `Positive` und
  `Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN)`), sonst mit `@Dezimalzahl` und den Regeln
  für Zahlen (`Digits`, `DecimalMin` …), die am String gelten (`shared.dezimal.Dezimalzahlen`); den Wert liefert
  `Dezimalzahlen.wert`, z.&nbsp;B. in einer Methode `betragAlsZahl()`. Nie `BigDecimal` im Request-DTO: Jackson
  läse auch eine JSON-Zahl. **Response-DTOs** behalten `BigDecimal`, `shared.dezimal.DezimalzahlAusgabe` schreibt ihn
  als String; Beträge bekommen vorher die Stellen der Währung (`Geld.fuerAusgabe`, Muster
  `Vertragswerte.fuerAusgabe`). Die Währung ist in Anfragen ein `String` mit `@NotNull @ErlaubteWaehrung` (ein Enum
  scheiterte schon beim Lesen des JSON), der Service wandelt sie mit `Waehrung.aus`.
- Die Nachkommastellen der Währung prüft die Aggregatregel des Objekts mit `shared.geld.Nachkommastellen` (Code
  `Nachkommastellen`, Parameter `stellen`), weil die Währung ein anderes Feld ist. Wechselt ein Objekt die Währung,
  gibt die Entity jeden Betrag durch `shared.geld.Waehrungswechsel.angepasst`, bevor die Regeln laufen: gerundet auf
  die neuen Stellen, nicht umgerechnet ([ADR 0033](entscheidungen/0033-summen-in-der-haushaltswaehrung.md); Beispiel
  `Vertrag.setzen`). Berechnungen bekommen die Stellen mit (Verträge: `Preisprognose.nachkommastellen`).
- `shared.geld.Betrag` (Wert und `Waehrung`) gibt es nur außerhalb eines Fachobjekts: Summen über mehrere Objekte und
  Beträge einzelner Objekte in Übersichten, als reiner Ausgabetyp. Nie eine einzige Währung annehmen: `Betrag.plus`
  rechnet nur innerhalb einer Währung. Summen über Objekte stehen in der Haushaltswährung (`HaushaltKontext.waehrung()`):
  jeder Betrag ungerundet mit dem Kurs seines Tages umgerechnet, erst die Summe gerundet; fehlt ein Kurs, fehlt das
  Objekt und die Antwort sagt es (`unvollstaendig`). Muster: `Vertragsuebersicht`
  ([ADR 0033](entscheidungen/0033-summen-in-der-haushaltswaehrung.md)).
- Wechselkurse liefert `shared.wechselkurse.Wechselkurse`: `kurs(quelle, ziel, datum)` für einen Tag,
  `kurse(quelle, ziel, von, bis)` als `Kursreihe` für einen Zeitraum (eine Abfrage, dann `am(datum)` je Tag). Es gilt
  der letzte Kurs bis zum Tag; `Kurs.datum` nennt, von wann er ist. Ohne Kurs ist das Ergebnis leer, damit muss der
  Aufrufer rechnen. Laden und Cache: [ADR 0031](entscheidungen/0031-wechselkurse-nur-im-cache.md).
- Gerechnet wird ungerundet, gerundet (`HALF_UP`) erst, wo ein Betrag entsteht oder ausgegeben wird; `Geld.mal`/
  `geteilt` runden sofort und taugen nur für den letzten Schritt
  ([ADR 0011](entscheidungen/0011-rundung-von-geldbetraegen.md)).
- Fachliche Daten sind `LocalDate`. „Heute“ ist `LocalDate.now(clock)` mit dem `Clock`-Bean
  (Europe/Berlin, `shared.zeit`), damit Tests das Datum festlegen können. Zeitstempel sind `Instant`, „jetzt“ ist
  `clock.instant()`; nie `Instant.now()` oder `LocalDate.now()` ohne `Clock`.
  Datumsfelder in **Request-DTOs** sind ein `String` mit `@PlausiblesDatum`
  ([ADR 0038](entscheidungen/0038-datum-als-string-und-strenges-lesen.md)): Es enthält `shared.zeit.Datum`
  (Form `JJJJ-MM-TT`, nicht bereinigt) und begrenzt auf 1900–2199, weil Extremwerte beim Weiterzählen einen Überlauf
  oder einen Datenbankfehler ergäben, also 500 statt 400. Den Wert liefert `shared.zeit.Datumswerte.wert`, z.&nbsp;B.
  in einer Methode `beginnAlsDatum()`. Nie `LocalDate` im Request-DTO: Jackson meldete eine falsche Form ohne Feld
  und läse `""` als `null`. Response-DTOs behalten `LocalDate`.
- Berechnungen gehören ins Backend, die SPA formatiert nur ([ADR 0010](entscheidungen/0010-berechnungen-nur-im-backend.md)).
  Gespeichert werden nur Angaben des Nutzers, abgeleitete Werte entstehen beim Lesen
  ([ADR 0014](entscheidungen/0014-abgeleitete-werte-nicht-speichern.md)).
- Spalten dafür: siehe [Datenbank](#datenbank).

## Datenbank

Das Datenbankschema wird ausschließlich über Flyway (`src/main/resources/db/migration`)
gepflegt; Hibernate prüft es nur (`ddl-auto: validate`). Jede neue Entity braucht daher eine
Migration, sonst startet die Anwendung nicht.

Namenskonvention: `V<n>__<modul>_<beschreibung>.sql` mit der nächsten freien Nummer, z.&nbsp;B.
`V<n>__vertraege_vertrag.sql`.
Bereits ausgelieferte Migrationen nicht mehr ändern, sondern eine neue anlegen.

Das Datenmodell steht in [`docs/datenmodell.md`](datenmodell.md). `DatenmodellExportTests` erzeugt es
aus dem Schema der Migrationen (ohne die Testmigrationen); die Datei ist eingecheckt wie `docs/module`,
gehört nach einer neuen Migration mit in den Commit, und die GitHub Action schlägt fehl, wenn sie nicht
aktuell ist. Tabellennamen beginnen mit dem Präfix ihres Moduls (`vertrag_…` in `vertraege`); ein neues
Präfix gehört in `MODUL_JE_PRAEFIX` des Tests, sonst schlägt er fehl.

Spalten für Geldbeträge und Datum:

| Java                       | Spalte(n)                                                |
|----------------------------|----------------------------------------------------------|
| `BigDecimal preis`         | `preis NUMERIC(19, 2)`                                   |
| `Waehrung waehrung`        | `waehrung VARCHAR(40)`, einmal am Fachobjekt (wie Enums) |
| `LocalDate buchungstag`    | `DATE`                                                   |
| `Instant angelegtAm`       | `TIMESTAMPTZ`                                            |
| Enum `Zahlweise zahlweise` | `zahlweise VARCHAR(40)`, `@Enumerated(EnumType.STRING)`  |

Enums werden als Name gespeichert, ohne `CHECK`-Constraint: Maßgeblich ist das Java-Enum, neue
Werte brauchen so keine Migration. Werte nicht umbenennen oder entfernen, ohne die Daten per
Migration anzupassen.

Die Namen eingebetteter Werte bildet Hibernate aus Feldname und Komponente
(`ImplicitNamingStrategyComponentPathImpl`), daher passen mehrere Beträge in eine Tabelle.

Lazy Sammlungen (`@ElementCollection`, `@OneToMany`) lädt Hibernate gebündelt für bis zu 100 Besitzer
(`default_batch_fetch_size` in `application.yml`): Wer über eine Liste von Entities läuft und ihre Sammlungen liest,
erzeugt keine Abfrage je Entity. Ein `join fetch` lohnt sich nur, wenn die Abfrage nach der Sammlung filtert
(z.&nbsp;B. `finanzen.buchung.BuchungRepository.findInAuszuegen`); bei großen Mengen vervielfacht es die Zeilen.
Die Zahl der Abfragen prüft ein Test über die Hibernate-Statistik, z.&nbsp;B. `BuchungExportTests`.

Migrationen nur für Tests liegen in `src/test/resources/db/migration` mit Versionen ab 1000.

Eine Migration, die bestehende Daten umschreibt, bekommt einen Test ohne Spring mit eigener Datenbank im
gemeinsamen Container (`TestcontainersConfiguration.postgres()`): Flyway bis zur Vorversion, Daten per SQL, dann
die neue Migration und das Ergebnis prüfen, z.&nbsp;B. `PreisGueltigAbMigrationTests`.

Fach-Entities erben von `shared.fachdaten.FachEntity` (ID, Haushalt, `@Version`, Audit-Spalten) und brauchen in
ihrer Tabelle diese Spalten (eine `VersionierteEntity` wie der Haushalt dieselben ohne `haushalt_id`):

```sql
id            UUID PRIMARY KEY,
haushalt_id   UUID        NOT NULL,  -- mit Index, siehe Trennung der Haushalte
version       BIGINT      NOT NULL,
angelegt_am   TIMESTAMPTZ NOT NULL,
angelegt_von  UUID,
geaendert_am  TIMESTAMPTZ NOT NULL,
geaendert_von UUID
```

Spring Data füllt die Audit-Spalten automatisch; `*_von` ist die Keycloak-ID des angemeldeten
Nutzers (leer ohne Anmeldung). Sie werden gespeichert, aber noch nicht ausgeliefert
([#42](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/42)). Fachlich bedeuten sie nichts: Braucht ein
Objekt z.&nbsp;B. einen Verantwortlichen, bekommt es dafür ein eigenes Feld statt `angelegt_von`.

Die Tabelle `nutzer` speichert nur die Keycloak-ID; E-Mail, Name und Passwort liegen
ausschließlich in Keycloak, die gebuchten Komponenten beim [Haushalt](#haushalte).

### Regeln in der Datenbank

Die Datenbank ist die letzte Absicherung der Regeln ([ADR 0024](entscheidungen/0024-validierung.md)); geprüft wird
zuerst in der Anwendung, die Datenbank lehnt nur ab, was trotzdem durchrutscht. Eine Liste aller Regeln steht in
[`docs/datenmodell.md`](datenmodell.md#regeln-in-der-datenbank).

- `NOT NULL` für jede Pflichtangabe, `UNIQUE` für alles, was eindeutig sein muss (auch über mehrere Spalten).
- `CHECK` nur für das, was immer gilt: Texte nicht leer (`btrim(x) <> ''`), feste Wertebereiche (Betrag größer 0,
  Prozent bis 100) und Regeln innerhalb einer Zeile (`bis >= von`, zur Art genau ein Wert). Fachlich gewählte
  Grenzen (Kündigungsfrist höchstens 24 Monate, Datum 1900–2199) bleiben nur in der Anwendung, sonst bräuchte jede
  Änderung eine Migration. Regeln über mehrere Tabellen bleiben in der Anwendung, Enums ohne `CHECK`.
- Fremdschlüssel nur innerhalb eines Moduls ([ADR 0005](entscheidungen/0005-keine-fremdschluessel-ueber-module.md)).
  **Kindtabellen eines Aggregats** (z.&nbsp;B. von `@ElementCollection`s wie `vertrag_preis`) verweisen mit
  `ON DELETE CASCADE` auf ihre Elterntabelle, damit sich das Aggregat auch per Massenlöschen oder SQL vollständig
  entfernen lässt (z.&nbsp;B. beim Löschen eines Haushalts). Verweise auf eigene Objekte im Modul
  (`kategorie.oberkategorie_id`) bekommen keine Kaskade: Was noch verwendet wird, soll sich nicht still mitlöschen.
  Verweise in ein anderes Modul (`vertrag.kategorie_id`, `buchung.kategorie_id`) sind nur eine ID; dass das Ziel
  nicht gleichzeitig verschwindet, sichert das Modul mit einer Sperre beim Zuordnen (`kategorien.Kategorien`,
  `fuerVertragZuordnen`, `fuerBuchungZuordnen`).
- Name `<tabelle>_<regel>`, z.&nbsp;B. `vertrag_anbieter_nicht_leer`; er steht im Log, wenn die Regel greift.
- Kein `NOT VALID`: Eine Regel gilt auch für die bestehenden Zeilen. Verletzt eine davon die neue Regel, bricht die
  Migration ab ([Update](betrieb.md#update), Schritt 7), statt sie still zu korrigieren; Bestandsdaten werden nicht
  migriert. Die Meldung nennt Regel und Tabelle.
- Test: `DatenbankregelnMigrationTests`, je Regel ein Verstoß, den sie ablehnt, und keine Regel `NOT VALID`.

## Build und Tests

```bash
./mvnw verify                                                # Build inkl. aller Tests
./mvnw test -Dtest=ModularityTests                           # einzelne Testklasse
./mvnw test -Dtest=SecurityConfigTests#healthIstOeffentlich  # einzelne Testmethode
./mvnw spring-boot:build-image -DskipTests                   # Container-Image bauen
```

Integrationstests starten PostgreSQL per Testcontainers und benötigen daher eine laufende
Container-Umgebung. Ein Container wird für den ganzen Testlauf geteilt. Fast alle Tests brauchen
Keycloak nicht: Sie simulieren die Session-Anmeldung mit `oidcLogin()` (Fachmodule:
`TestHaushalt.anmeldung()`), alle Zugriffe auf Keycloak sind Mocks. `jwt()` passt nicht, weil das
Backend keine Bearer-Tokens annimmt. Nur die Tests mit `@KeycloakTest` laufen gegen einen echten
Keycloak (siehe unten). `ModularityTests` prüft die Modulstruktur
mit Spring Modulith und schreibt die [Modul-Dokumentation](#module).

Prüfungen der Doku (alle Markdown-Dateien in `README.md`, `CLAUDE.md`, `docs/` und `.github/`; Meldungen mit Datei und
Zeile):

- `DokuTests` (ohne Container): relative Links zeigen auf vorhandene Dateien, Anker gibt es im Ziel (Überschriften
  nach GitHub-Art, `<a id="…">`); jede ADR steht genau einmal im Index, und jeder Link auf eine andere ADR in der
  Statusspalte steht auch in der Statuszeile der ADR. Codeblöcke zählen nicht.
- `DokuTests` prüft auch Namen in Backticks: Testklassen (`…Tests`, auch `#methode`), Pfade ab `src/`, `scripts/`,
  `docs/`, `.github/`, `docker/`, `betrieb/` oder `.run/` (ohne Platzhalter wie `<modul>`) und qualifizierte Namen,
  die mit einem Modul oder einer Tabelle beginnen. Ein qualifizierter Name ist ein Paket, eine Klasse (dahinter
  Member, die in der Datei vorkommen) oder `tabelle.spalte` aus dem [Datenmodell](datenmodell.md). Daher immer ab dem
  Modul schreiben (`vertraege.vertrag.regeln`; ab dem Unterpaket geschrieben, wäre der Name mit der Tabelle `vertrag`
  verwechselbar). Unqualifizierte Klassennamen prüft niemand.
- `OpenApiExportTests`: die Tabelle „Endpunkte“ in [API](api.md#endpunkte) nennt genau die Endpunkte der
  OpenAPI-Beschreibung (ohne `/actuator`), und jede Komponente mit Endpunkten hat `docs/api/<modul>.md` und eine Zeile
  in der Tabelle der Fachmodule; jeder Fehlercode steht in der Doku.

### Aufbau der Tests

Jede abweichende Konfiguration (eigene `@MockitoBean`s, Properties, Profile) erzeugt einen
eigenen Spring-Kontext und verlangsamt den Build. Daher gibt es vier Annotationen
(unter `src/test`, Paket `de.bochmann.haushaltsbuch`):

| Annotation         | Wofür                                              | Kontext                         |
|--------------------|----------------------------------------------------|---------------------------------|
| `@IntegrationTest` | Web- und Security-Tests (MockMvc, Filterkette), modulübergreifende Abläufe | ganze Anwendung, ein gemeinsamer Kontext |
| `@ModuleTest`      | Fachlogik eines Moduls (Services, Repositories)    | nur das Modul der Testklasse, `shared` und `kategorien` (`@ApplicationModuleTest`), einer je Modul |
| `@FachmodulTest`   | wie `@ModuleTest`, für Fachmodule mit Fach-Entities | wie `@ModuleTest`, `HaushaltAbfrage` als Mock |
| `@KeycloakTest`    | Anbindung an Keycloak ohne Mocks                   | ganze Anwendung plus Keycloak-Testcontainer, ein eigener Kontext |

`@IntegrationTest` setzt Profil `dev`, Testcontainers und MockMvc und ersetzt alle
Keycloak-Zugriffe:

- `Identitaetsanbieter` (Admin API), `KeycloakRealm` (Sitzungsdauer aus dem Realm, liefert vor jedem Test 10 Stunden)
  und `KeycloakTokenClient` (Token-Endpunkt) sind Mocks,
  `Anmeldung` ist ein Spy (arbeitet echt gegen den gemockten Token-Endpunkt, lässt sich aber
  mit `verify`/`doThrow` steuern). Ebenso ist `Buchungsuebernahme` ein Spy, damit ein Test die Übernahme eines
  Imports mittendrin scheitern lassen kann (`KontoimportUebernahmeTests`).
- Der Health-Indikator `keycloakHealthIndicator` ist ein Mock und meldet vor jedem Test `UP` (`KeycloakErreichbar`).
- MockMvc baut ein eigenes `DispatcherServlet`, das nicht alle `spring.mvc.*`-Einstellungen übernimmt;
  `MockMvcWieImBetrieb` gleicht an, worauf Tests sich verlassen (`publish-request-handled-events`).
- Sessions liegen auch in Tests per Spring Session in der Datenbank und werden über das Cookie gefunden; eine
  `MockHttpSession` (`.session(...)`) sieht die Anwendung nicht. Tests mit echter Anmeldung über
  `POST /api/anmeldung` nehmen das Cookie mit `TestSitzung.aus(ergebnis)` und schicken es mit `.with(sitzung)`;
  Inhalt und Bestand der Session prüfen sie über das `SessionRepository` (`sitzung.attribut(...)`,
  `sitzung.beendet(...)`).

`Mailversand` ist in `@IntegrationTest` ein Mock; die Mails selbst prüft `MailversandTests`. [Jobs](#jobs) laufen in
Tests nicht von allein.

Statt der EZB liefert `FesteKurse` (`@Primary`-`Kursquelle`) die Wechselkurse, in `@IntegrationTest` wie in `@ModuleTest`: an jedem Werktag
derselbe Kurs je Währung (`FesteKurse.jeEuro`), kein Test geht ins Internet. Feinheiten der Umrechnung (Kurs am
Abbuchungstag, fehlender Kurs) prüfen Tests ohne Spring mit eigenen Kursen.

Tests holen sich die Mocks per `@Autowired` und legen ihr Verhalten mit `when(...)` fest; Spring
setzt sie nach jedem Test zurück. `KeycloakTokenClient` gehört zu den Interna von `anmeldung`; Tests anderer Module
lassen eine Anmeldung mit `GemockteAnmeldung.nimmtAn(...)` gelingen (z.&nbsp;B. die Registrierung, die danach anmeldet). Eigene `@MockitoBean`s nur in begründeten Ausnahmen, ebenso
`@DirtiesContext` (Beispiel: `CsrfCookieTests`: `csrf()` aus spring-security-test ersetzt das CSRF-Repository im
geteilten Kontext dauerhaft, ein Test, der das echte Cookie `XSRF-TOKEN` prüft, braucht deshalb einen frischen Kontext).

`@KeycloakTest` prüft die Anbindung an Keycloak ohne Mocks: ganze Anwendung wie `@IntegrationTest`,
dazu ein Keycloak-Testcontainer (`KeycloakTestcontainer`) mit dem Realm-Import aus
`docker/keycloak/import`, demselben Image wie in `compose.yaml` und dem Client-Secret aus dev. So
fällt ein Keycloak-Update, das die Anbindung bricht, schon im Build auf. Getestet werden die Admin
API (`KeycloakAdminApiTests`), Token-Endpunkt, Registrierung, Anmeldung und Abmeldung über HTTP
und der Systemstatus (`KeycloakAnbindungTests`). Der Kontext ist ein eigener und der Container
startet einmal je Testlauf (etwa 10&nbsp;s); deshalb bleiben diese Tests in den beiden Klassen,
ohne eigene Mocks oder Properties. Alle Tests teilen sich einen Realm, jeder legt Konten mit
eigener E-Mail an. Nicht abgedeckt sind die Migration einer bestehenden Keycloak-Instanz und das
Erneuern über `SitzungErneuernFilter` nach Ablauf des Access Tokens; die bleiben Handtest.

`@ModuleTest` startet nur die Beans des eigenen Moduls, von `shared` und von `kategorien`. `shared` ist ausdrücklich
eingebunden (`extraIncludes`), weil Spring Modulith sonst alle Beans außerhalb des Moduls entfernt,
auch `FachdatenConfig` (Auditing, Trennung der Haushalte) und das `Clock`-Bean; `kategorien`, weil Verträge und
Buchungen ihren Katalog brauchen und ihn die Tests per `TestKategorien.katalogAnlegen` anlegen. Greift das Modul auf
Beans anderer Module zu, schlägt der Start fehl; diese dann in der Testklasse mit `@MockitoBean`
ersetzen. Security-Konfiguration und Keycloak (Modul `anmeldung`) fehlen; deshalb prüft Boot dort nicht, ob es den
Health-Indikator `keycloak` der Gruppe `systemstatus` gibt. Spring Modulith legt sonst eine Testinstanz für alle Tests einer Klasse an
(`@TestInstance(PER_CLASS)`); `@ModuleTest` stellt wieder eine je Testmethode ein, Felder wie
`private final UUID haushalt = UUID.randomUUID()` sind also in jedem Test neu.

Fachmodule testen ihre Services und Repositories mit `@FachmodulTest`. `shared` braucht
`HaushaltAbfrage`, die das Modul `haushalt` implementiert; dort ist sie ein Mock. Braucht der Test die Währung des Haushalts (Summen), stubbt er
`when(haushaltAbfrage.waehrungVon(haushalt)).thenReturn(Optional.of(Waehrung.EUR))`. Den Haushalt setzt der Test
selbst, und die Transaktion beginnt darin, daher Testklasse und -methode nicht `@Transactional`:

```java
@FachmodulTest
class VertragServiceTests {

	@Test
	void legtVertragAn() {
		var vertrag = HaushaltKontext.fuer(UUID.randomUUID(), () -> vertragService.anlegen(anfrage));
		…
	}

}
```

Endpunkte, Security und der Pflicht-Test zur Trennung der Haushalte laufen weiter mit
`@IntegrationTest`. Reine Berechnungen (z.&nbsp;B. Kündigungstermine) sind Klassen ohne Spring und
bekommen Unit-Tests mit fester `Clock` bzw. festem Datum.
Testdaten anderer Module in einem `@IntegrationTest` über deren öffentliche API anlegen
(z.&nbsp;B. `HaushaltService.anlegen(...)`), nicht über Mocks.

Unit-Tests ohne Spring (z.&nbsp;B. `KeycloakTokenClientTests`) brauchen keine der Annotationen.

Zum lokalen Start mit Testcontainers statt Docker Compose:
`TestHaushaltsbuchBackendApplication` (unter `src/test`) ausführen.

Die GitHub Action `.github/workflows/build.yml` führt bei jedem Push auf `main` und bei jedem
Pull Request `./mvnw verify` aus. Anzahl der Tests, Fehlschläge und die Abdeckung stehen als Check
„Ergebnisse Tests“ im Pull Request und im Job-Summary, auch bei grünem Build. Die Abdeckung misst
JaCoCo in `verify`, ohne Mindestwert; der Bericht liegt lokal unter `target/site/jacoco/index.html`
und in der CI als Artefakt `abdeckung`. Bei Fehlern lädt die Action zusätzlich die Testberichte
(`surefire-reports`) hoch.

Dependabot (`.github/dependabot.yml`) öffnet Pull Requests für neue Versionen: Maven und die Images aus
`compose.yaml` und `betrieb/compose.yaml` wöchentlich (montags), GitHub Actions monatlich. Major-Updates
von PostgreSQL sind ausgenommen, weil sie eine Datenmigration brauchen. Keycloak-Updates vor dem
Merge zusätzlich zu `@KeycloakTest` von Hand testen: die Migration einer bestehenden Instanz
(dev-Volume) mit Registrierung und Anmeldung.

Die Versionen von PostgreSQL und Keycloak stehen nur in den beiden Compose-Dateien, die von Mailpit nur in
`compose.yaml`. Die Tests lesen
ihr Image aus `compose.yaml` (`ComposeImages`), es gibt also für dev und Tests eine Version.
`betrieb/compose.yaml` muss dieselben Images von PostgreSQL und Keycloak haben; Dependabot ändert beide Dateien im selben PR,
und `ComposeImagesTests` schlägt fehl, wenn sie abweichen. Die Images von Backend und Frontend im
Betriebspaket setzt das Release, nicht Dependabot ([Veröffentlichen](../README.md#veröffentlichen)).

Alle Actions in `.github/workflows` und `.github/actions` sind per Commit-SHA eingebunden, mit der Version als
Kommentar (`uses: actions/checkout@<sha> # v7.0.1`); einen Tag kann der Betreiber der Action auf anderen Code
umbiegen, einen SHA nicht. `ActionsTests` (ohne Container) scheitert an jedem `uses:` ohne SHA oder ohne
Versionskommentar, erlaubt sind nur Pfade aus diesem Repo (`./…`). Dependabot hebt SHA und Kommentar zusammen an.
Den SHA zu einem Tag liefert `gh api repos/<owner>/<repo>/commits/<tag> --jq .sha`.

### Schwachstellen im Image

Bekannte Schwachstellen in Betriebssystem und Bibliotheken (JARs) findet Trivy (`.github/actions/image-scannen`).
Gemeldet wird `HIGH` und `CRITICAL`, aber nur, wenn es einen Fix gibt (`--ignore-unfixed`); ein Fund ohne Ausweg
blockierte sonst jedes Release. Das Ergebnis steht als Tabelle im Job-Summary. Die Trivy-Version steht als
`version` in der Action, weil das neueste Release von `trivy-action` (v0.36.0) noch v0.70.0 mitbringt und Ubuntu
26.04 des Images erst Trivy 0.71.0 kennt. Dependabot hebt nur die Action an; die Version wird von Hand nachgezogen und
fällt weg, sobald die Action eine mindestens so neue mitbringt. Gescannt wird:

- im Release (`.github/workflows/release.yml`) das gebaute Image vor dem Push; ein Fund verhindert die
  Veröffentlichung. Schon veröffentlichte Tags scannt niemand nachträglich.
- jeden Montag (`.github/workflows/schwachstellen.yml`, auch von Hand startbar) das Image, wie es das nächste
  Release bauen würde; ein Fund lässt den Lauf scheitern (Mail), blockiert aber nichts. Im selben Lauf werden die
  übrigen Images aus `betrieb/compose.yaml` (PostgreSQL, Keycloak) gescannt; sie melden nur und scheitern nie.

Anders als im Frontend scannen Pull Requests nicht: `build.yml` baut kein Image, die Buildpacks kosten einige
Minuten, und Funde kommen fast nie aus dem eigenen Code. Ein Fund wird behoben, nicht weggeklickt: Bei einem
Betriebssystem-Paket reicht meist ein neuer Build (`spring-boot:build-image` holt Builder und Run-Image jedes Mal
frisch), bei einer JAR das Update aus dem nächsten Dependabot-PR oder eine höhere Version in der `pom.xml`.
PostgreSQL und Keycloak beheben wir nur über ihre Updates. Betrifft ein Fund das Image nachweislich nicht, kommt
seine CVE-ID in `.trivyignore`, darüber ein Kommentar mit Begründung, Issue und Datum und dahinter ein Ablaufdatum
(`exp:JJJJ-MM-TT`), damit er wieder auffällt. Lokal läuft der Scan nicht in `alles-pruefen.sh`; bei Bedarf nach
`./mvnw spring-boot:build-image -DskipTests`:

```bash
podman save --output /tmp/image.tar ghcr.io/bjoernb94/haushaltsbuch-backend:<version>
podman run --rm -v /tmp/image.tar:/image.tar:ro -v ./.trivyignore:/.trivyignore:ro docker.io/aquasec/trivy \
  image --input /image.tar --severity HIGH,CRITICAL --ignore-unfixed --ignorefile /.trivyignore
```

## Testkonten

Für Prüfungen von Hand gegen das echte Backend legt ein Skript feste Konten mit passenden Verträgen und Bankkonten an.
Backend und Keycloak müssen laufen, das Backend mit dem aktuellen Stand:

```bash
python3 scripts/testdaten.py                              # gegen http://localhost:8080
python3 scripts/testdaten.py --url http://localhost:8081  # anderer lokaler Port
```

Es braucht nur Python 3.9 oder neuer (das von macOS reicht) ohne Zusatzpakete und arbeitet über die öffentliche API. Beliebig oft ausführbar:
Neue Konten registriert es in beiden Schritten (Konto, dann Haushalt in EUR). Vorhandene Konten bleiben, fehlt ihnen
der Haushalt, richtet es ihn ein; ihre Verträge werden ersetzt (die IDs ändern sich also) und ihre Komponenten wieder
auf den Stand der Tabelle gesetzt, falls sie z.&nbsp;B. in den Einstellungen geändert wurden. Ebenso ersetzt es die
Bankkonten samt Buchungen, auch von Hand angelegte. In Konten mit Vertragsbereich richtet es eine eigene, eine
umbenannte und eine ausgeblendete Kategorie ein und setzt sie bei jedem Lauf wieder auf seine Angaben. Die Daten hängen vom heutigen Tag ab; erneutes Ausführen bringt den Stand wieder in Ordnung. Ein Lauf dauert etwa eine Minute, die meiste Zeit für die Buchungen. Die E2E-Tests der SPA nutzen diese
Konten nicht.

| Konto | Komponenten | Verträge | Bankkonten |
|---|---|---|---|
| `testkonto.alles@example.org` | alle vier | alle Fälle (siehe Kopf des Skripts), mehr anstehende Fristen, als die Übersicht nennt | bei ING, Deutscher Bank und anderen Banken, auch in USD und ISK und mit IBANs anderer Länder; im ING-Haushaltskonto gut 200 Buchungen von Hand über gut ein Jahr (alle Fälle der Liste und der Suche, einige mit Kategorie, siehe Kopf des Skripts), im ING-Gemeinschaftskonto eine realistische Menge (gut 1.700 über drei Jahre), im Gehaltskonto eine, in USD und ISK wenige, die übrigen ohne Buchungen |
| `testkonto.leer@example.org` | `VERTRAGSUEBERSICHT` | keine | – |
| `testkonto.ohne-fristen@example.org` | `VERTRAGSUEBERSICHT` | nur Verträge ohne anstehende Frist | – |
| `testkonto.nur-euro@example.org` | `VERTRAGSUEBERSICHT` | alle Fälle außer denen in Fremdwährung, damit das Skript die Summen der Übersicht nachrechnen kann | – |
| `testkonto.ohne-vertragsbereich@example.org` | `PORTFOLIO` | keine | – |

Passwort aller Konten: `Testkonto-1!`. Es gilt nur lokal und darf nirgends sonst verwendet werden. Das Skript
bricht ab, wenn der Host nicht `localhost`, `127.0.0.1` oder `::1` ist oder `/v3/api-docs` nicht antwortet (nur
im dev-Profil). Ein zweites Konto zeigt auch, dass Verträge eines fremden Haushalts mit 404 antworten.

Welche Fälle das Konto `alles` abdeckt und was das Skript je Fall prüft, steht im Kopf von
`scripts/testdaten.py`.

## Arbeitsweise mit Git

Dieser Abschnitt gilt für Backend und Frontend; `docs/entwicklung.md` im Frontend nennt nur, was dort anders ist.
Wie ein Release beider Repos entsteht, steht im [README](../README.md#veröffentlichen).

Auf `main` wird nicht direkt committet. Jede Änderung entsteht auf einem eigenen Branch und
kommt per Pull Request nach `main`, sobald der Build grün ist.

- Branch-Namen: `feature/<kurzname>` für neue Funktionen, `fix/<kurzname>` für Fehlerbehebungen,
  `docs/<kurzname>` für reine Doku-Änderungen, `chore/<kurzname>` für Wartung (Abhängigkeiten,
  Konfiguration, Umbauten ohne neue Funktion). Gehört der Branch zu einem Issue, die Nummer
  voranstellen, z.&nbsp;B. `feature/14-haushalt`.
- Das Label des Pull Requests richtet sich nach dem Präfix des Branches: `feature/` → `enhancement`, `fix/` → `bug`,
  `docs/` → `documentation`, `chore/` → `technisch`. Danach gruppiert das Release seine Notes
  (`.github/release.yml`); ein PR ohne Label landet unter „Sonstiges“.
- Im Pull Request das Issue mit `Closes #<nummer>` verknüpfen, damit es beim Merge geschlossen wird.
- Issues entstehen über die Vorlagen in `.github/ISSUE_TEMPLATE/` (Aufgabe, Fehler), jedes mit „Fertig, wenn“;
  auch ein per `gh issue create` angelegtes Issue folgt ihrer Gliederung. Die Aufgabe setzt kein Label, der Fehler `bug`.
- Die PR-Vorlage (`.github/pull_request_template.md`) fragt nur, was die CI nicht prüft (im Backend: ADR, neues
  Fachmodul, Migrationen, Testdaten, Frontend-PR, Doku).
- Branches nach dem Merge löschen.

### Skripte für den Ablauf

Wiederkehrende Schritte eines Tickets liegen als Skripte in `scripts/`; jedes erklärt sich mit `--help`. Sie
laufen unter Linux und macOS, also auch mit dessen Bash 3.2 und BSD-Werkzeugen: keine assoziativen Arrays
(`declare -A`), leere Arrays unter `set -u` nur als `${liste[@]+"${liste[@]}"}`, kein `sed -i` und kein `\x1b` in `sed`.
`ticket-starten.sh`, `pr-anlegen.sh` und `ci-fehler.sh` gibt es gleich im Frontend.

- **`scripts/ticket-starten.sh <typ> [<issue>] <kurzname>`:** holt `main`, legt den Branch
  `<typ>/<issue>-<kurzname>` ohne Upstream an (mit `origin/main` als Upstream ginge `git push` nach `main`)
  und zeigt das Issue mit Kommentaren sowie den Stand aller darin genannten Issues und PRs, auch im
  Frontend. `--zeigen <issue>` zeigt nur, ohne Branch.
- **`scripts/alles-pruefen.sh`:** `./mvnw verify` wie in der CI und danach, ob die erzeugte Doku
  (`docs/module`, Moduldiagramm in `docs/architektur.md`, `docs/openapi.json`, `docs/datenmodell.md`) committet ist,
  wie die CI („… ist nicht aktuell“); dann `ModularityTests`, `OpenApiExportTests` und `DatenmodellExportTests`
  ausführen und die geänderten Dateien committen. Am Ende eine Übersicht mit den
  fehlgeschlagenen Tests, die Ausgabe liegt in `target/pruefen/`. Setzt `JAVA_HOME` (unter macOS über
  `/usr/libexec/java_home -v 25`) und unter Linux `DOCKER_HOST`, wenn sie fehlen. Maven-Argumente nach `--`, z.&nbsp;B. `-- -Dtest='Vertrag*'`.
- **`scripts/pr-anlegen.sh [-x <stichwort>]… <datei>`:** pusht den Branch und legt den PR an: Label nach
  Präfix, Milestone aus dem Issue, `Closes #<n>`, die Checkliste der Vorlage mit den per `-x` abgehakten Punkten.
  Die Datei enthält den Text für „Worum geht es?“; weitere Optionen mit `--help`.
- **`scripts/ci-fehler.sh [<pr>|<branch>]`:** woran die CI gescheitert ist, z.&nbsp;B. bei einem
  Dependabot-PR: je fehlgeschlagenem Job der Schritt und nur die aussagekräftigen Zeilen (fehlgeschlagene
  Tests mit Meldung, Compiler- und GitHub-Fehler), ohne die Stacktraces, die Tests absichtlich ins Log
  schreiben. `-l <lauf-id>` wertet einen bestimmten Lauf aus; das ganze Log liegt in `target/ci-fehler/`.

## Namen und Sprache

- **Fachbegriffe deutsch**, mit dem Namen aus dem [Glossar](glossar.md): in Klassen, Methoden, Feldern, Tabellen,
  API-Pfaden und auch in Testklassen und Testmethoden (`healthIstOeffentlich`, nicht `healthIsPublic`). Umlaute
  werden umschrieben (`Kuendigung`, `vertraege`).
- **Technische Rollen als englische Endung:** `Controller`, `Service`, `Repository`, `Config`, `Tests`, `Exception`
  (`VertragController`, `KonfliktException`); ebenso feste Namen aus Bibliotheken (`HealthIndicator`, `@TenantId`,
  `setUp`).
- **Fehler:** `code` deutsch, `detail` englisch (siehe [Fehler im Code](#fehler-im-code)).
- **Neue Fachbegriffe** kommen erst ins Glossar, dann in den Code. „Konto“ ist immer das Nutzerkonto in Keycloak.

## Formatierung

Die Regeln stehen in der `.editorconfig`, nicht in den IDE-Einstellungen: für alle Editoren Zeichensatz, LF,
Einrückung (Tabs in Java und `pom.xml`, sonst Spaces) und `max_line_length = 120` als Hinweis, für IntelliJ
zusätzlich die `ij_*`-Einträge, wo der Code vom IntelliJ-Standard abweicht (keine Stern-Importe, Fortsetzungszeilen
nicht an Klammern ausgerichtet, `else`/`catch`/`finally` in eigener Zeile, Javadoc unformatiert). „Reformat Code“
auf das ganze Projekt ändert damit nichts; ändert es doch etwas, ist der Code oder die `.editorconfig` anzupassen.
Nicht formatiert werden Migrationen (Flyway prüft ihre Prüfsumme), Markdown (von Hand umbrochen), der Realm-Export,
die Run Configurations und die erzeugten Dateien.

Eine Prüfung im Build gibt es bewusst nicht (#244). IntelliJs Kommandozeilen-Formatter (`idea format`) liest die
`.editorconfig` nicht; zum Prüfen ohne IDE bräuchte er die Regeln als Code-Style-XML (`-s`).

## IntelliJ Run Configurations

Unter `.run/` liegen gemeinsame Run Configurations (Spring-Boot-Start, „Umgebung starten“ und
„Umgebung stoppen“ für PostgreSQL, Keycloak und Mailpit aus `compose.yaml` sowie Maven-Aufrufe für Build, Tests,
Dependency-Checks, Image-Build und Flyway). „Run Backend“ startet die Umgebung nicht mit, damit sich das
Backend neu starten lässt, ohne dass die Datenbank neu startet. Die Konfigurationen enthalten die lokalen
Dev-Werte (DB `haushaltsbuch` auf `localhost:5432`). Wie Testcontainers und der Image-Build den Podman-Socket finden,
steht im [README](../README.md), Hinweis für Podman. `flyway:info` / `flyway:validate` arbeiten direkt gegen die
lokale Datenbank; die Migration selbst führt Spring Boot beim Start aus.

„Run Backend“ führt vor dem Start `generate-resources` mit Maven aus. IntelliJs eigener Build
erzeugt `META-INF/build-info.properties` und `git.properties` nicht, ohne sie nennt
`/actuator/info` weder Version noch Commit.
