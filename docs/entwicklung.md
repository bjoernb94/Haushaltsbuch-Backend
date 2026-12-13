# Entwicklung

Konventionen für die Arbeit am Backend: Module, Fachdaten, Datenbank, Tests und Git. Die
Gründe für die wichtigsten Entscheidungen stehen unter [Entscheidungen](entscheidungen/README.md).

## Module

Paketiert nach Fachbereichen, nicht nach technischen Schichten. Jedes direkte Unterpaket von
`de.bochmann.haushaltsbuch` ist ein Spring-Modulith-Modul, deklariert in seiner `package-info.java`
(Übersicht und Diagramm: [README](../README.md#projektstruktur)). Regeln, die `ModularityTests` prüft:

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

`ModularityTests` schreibt außerdem die Modul-Dokumentation nach [`docs/module`](module). Ändern
sich Module oder Abhängigkeiten, gehören die neu erzeugten Dateien mit in den Commit, und das
Mermaid-Diagramm im README wird angepasst. Die GitHub Action schlägt fehl, wenn `docs/module` nicht
dem eingecheckten Stand entspricht.

### Aufbau eines Fachmoduls

Innerhalb eines Fachmoduls wird nach Themen in Unterpakete geteilt, jedes Thema mit allem, was
dazugehört (Entity, Repository, Service, Controller, DTOs). Ein Thema bekommt ein eigenes Paket,
sobald es eine eigene Entity oder einen eigenen Endpunkt hat oder eine in sich geschlossene fachliche
Aufgabe ist: reine Berechnungen ohne Spring (`berechnung`, bei mehreren Themen wieder mit
Unterpaketen) oder Regeln über mehrere Felder (`vertrag.regeln`). Nach technischer Schicht wird nie
aufgeteilt, also keine Sammelpakete wie `dto` oder `validierung`. Beispiel `vertraege`:

```
vertraege
├── package-info.java   Modul-Deklaration; im Wurzelpaket nur, was andere Module nutzen dürfen
├── vertrag             Vertrag mit seinen Teilen (VertragPreis, VertragUnterbrechung …),
│   │                   VertragRepository, VertragService, VertragController, Anfragen und Antworten
│   ├── regeln          Aggregatregeln (Vertragsregeln), Vorbedingungen der Wiederaufnahme
│   │                   (Wiederaufnahmeregeln) und die Schnittstellen, die Speichern und Vorschau teilen
│   │                   (Berechnungsangaben, Preisangabe …)
│   └── vorschau        POST /api/vertraege/vorschau: Controller, Service, Anfrage und Antwort
├── kategorie           VertragKategorie, Repository, Service, Controller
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
- Unterpakete hängen nur in eine Richtung voneinander ab, ohne Zyklen: `vertrag` → `regeln` →
  `berechnung`, `vorschau` → `regeln`/`berechnung`, in `berechnung` `uebersicht` → Wurzel →
  `kosten` → `preis` → `laufzeit`.
  Das gilt auch für Javadoc: Gegen die Richtung `{@code …}` statt `{@link …}`, sonst braucht es einen Import.
- Teile eines Aggregats (z.&nbsp;B. `VertragPreis` in `vertrag_preis`) bleiben im Paket der Entity, weil
  sie nur über sie geladen und geändert werden; eigene Pakete hießen, ihre Felder `public` zu machen.
- Braucht ein anderes Modul etwas, liegt es im Wurzelpaket (Service-Fassade, Ereignisse). Ist das
  nicht sinnvoll, ein Unterpaket mit `@NamedInterface` freigeben.
- Kleine Module ohne Themen (wie `haushalt`) liegen flach im Wurzelpaket.

### Ereignisse zwischen Modulen

Muss ein Modul andere über etwas informieren, ohne von ihnen abzuhängen, veröffentlicht es ein Application Event
(`ApplicationEventPublisher`); die anderen hören darauf ([ADR 0028](entscheidungen/0028-ereignisse-synchron.md)).
Beispiel: `haushalt` veröffentlicht `HaushaltGeloescht`, wenn das letzte Mitglied sein Konto löscht, und jedes
Fachmodul löscht darauf die Daten des Haushalts (`vertraege`: `vertrag.HaushaltLoeschung`).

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

- Tabellen: `haushalt` (`id`, optionaler `name`, `angelegt_am`), `haushalt_mitglied`
  (`haushalt_id`, `nutzer_id`) und `haushalt_komponente`. Vorerst gehört ein Nutzer zu genau
  einem Haushalt (Unique auf `nutzer_id`); das Schema erlaubt mehrere Mitglieder je Haushalt.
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
- **Ohne Request** (Jobs): `HaushaltKontext.fuer(haushaltId, () -> …)`; die
  Transaktion muss darin beginnen, weil Hibernate den Haushalt beim Öffnen der Session liest. Die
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
  `fuer(...)` dürfen nur Klassen mit `@WechseltHaushalt("Begründung")` aufrufen (z.&nbsp;B. der Job oder der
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
  Zeilen (z.&nbsp;B. Standardkategorien mit `haushalt_id IS NULL` und eigene eines Haushalts) nutzen
  kein `@TenantId` und filtern selbst mit `HaushaltKontext.id()`; ihre Entity trägt
  `@OhneHaushaltstrennung("Begründung")` (heute `VertragKategorie`).
- **Architekturtest:** `HaushaltstrennungArchitekturTests` lässt den Build scheitern, wenn eine Entity mit eigener
  `haushalt_id` weder von `FachEntity` erbt noch `@OhneHaushaltstrennung` trägt, eine `FachEntity` selbst
  `haushalt_id` oder `@TenantId` deklariert, eine Klasse ohne `@WechseltHaushalt` `HaushaltKontext.fuer` aufruft
  oder eine Tabelle mit `haushalt_id` im Flyway-Schema zu keiner solchen Entity gehört. Ausgenommen sind nur die
  Tabellen, in denen `haushalt_id` den Besitzer meint (`haushalt_mitglied`, `haushalt_komponente`).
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
  leer dort nicht zu `null` wird.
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
- **Paging** über `Pageable` und `Page`; die Serialisierung als stabiles DTO stellt `FachdatenConfig` ein.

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
- **Je Controller:** `@Tag(name = "…")` mit dem Fachbereich (z.&nbsp;B. `Verträge`), damit erzeugte
  Clients sinnvoll gruppiert sind. Öffentliche Endpunkte zusätzlich `@SecurityRequirements` ohne
  Inhalt.
- **`POST` mit `ResponseEntity.created(...)`:** zusätzlich `@ResponseStatus(HttpStatus.CREATED)` an die
  Methode, sonst steht in der Beschreibung 200 statt 201.
- **DTO-Namen** werden zu Schemanamen, ohne Paket: in der ganzen Anwendung eindeutig wählen
  (`VertragKategorieAntwort`, nicht `KategorieAntwort`), sonst überschreibt ein Schema still das andere.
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
  die einzelnen Regeln (`Positive`, `Digits`) mit ihren `parameter`n, und die SPA braucht keine neuen Codes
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
- **Jobs ohne Nutzer** überspringen ein ungültiges Aggregat: je Aggregat eine eigene Transaktion (nach einer
  Exception beim Flush ist die Hibernate-Session unbrauchbar), `UngueltigeEingabeException` fangen (beim Commit als
  Ursache einer `TransactionSystemException`), die ID des Aggregats mit den Pfaden und Codes protokollieren (keine
  Werte, siehe [Logs](#logs)) und nichts korrigieren.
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
- Fehlermeldungen von PostgreSQL kommen ohne „Detail“ (`logServerErrorDetail: false` in `application.yml`): Dort
  stünden bei einem verletzten Constraint die Werte der Zeile.
- Was Keycloak, Reverse Proxy und nginx loggen und wie lange das aufbewahrt wird, ist Sache des
  Betriebs (#83).

## Geldbeträge und Datum im Code

- Die Währung steht einmal am Fachobjekt (Feld `waehrung`, Enum `shared.geld.Waehrung`), nicht an jedem Betrag
  ([ADR 0030](entscheidungen/0030-waehrung-je-haushalt.md)); der Haushalt hat eine als Vorbelegung und Zielwährung.
  Beträge innerhalb eines Fachobjekts sind `BigDecimal`, in Entity und DTO, eingegeben wie berechnet; Rechenhilfen in
  `shared.geld.Geld` (`normiert`, `gerundet`, `mal`, `geteilt`; die rundenden mit den Nachkommastellen der Währung,
  `Waehrung.nachkommastellen()`, 2 oder bei `ISK` 0). Request-DTOs prüfen sie mit
  `@Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN)`, Preise u.&nbsp;ä. mit `@Preisbetrag`
  (dasselbe plus `@Positive`);
  die Währung ist dort ein `String` mit `@NotNull @ErlaubteWaehrung` (ein Enum scheiterte schon beim Lesen des JSON),
  der Service wandelt sie mit `Waehrung.aus`. Records mit Beträgen normieren sie im Konstruktor (`Geld.normiert`),
  damit derselbe Betrag aus Anfrage und Datenbank gleich ist.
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
  Datumsfelder in Anfrage-DTOs bekommen `@PlausiblesDatum` (1900–2199): Extremwerte ergäben sonst beim
  Weiterzählen einen Überlauf oder einen Datenbankfehler, also 500 statt 400.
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
  entfernen lässt (z.&nbsp;B. beim Löschen eines Haushalts). Verweise auf eigene Objekte (`vertrag.kategorie_id`)
  bekommen keine Kaskade: Was noch verwendet wird, soll sich nicht still mitlöschen.
- Name `<tabelle>_<regel>`, z.&nbsp;B. `vertrag_anbieter_nicht_leer`; er steht im Log, wenn die Regel greift.
- Neue `CHECK`s `NOT VALID`: Bestandsdaten werden nicht migriert, die Regel gilt für jede neue und geänderte Zeile.
- Test: `DatenbankregelnMigrationTests`, je Regel ein Verstoß, den sie ablehnt.

## Build und Tests

```bash
./mvnw verify                                     # Build inkl. aller Tests
./mvnw test -Dtest=ModularityTests                # einzelne Testklasse
./mvnw test -Dtest=SecurityConfigTests#healthIsPublic   # einzelne Testmethode
./mvnw spring-boot:build-image -DskipTests        # Container-Image bauen
```

Integrationstests starten PostgreSQL per Testcontainers und benötigen daher eine laufende
Container-Umgebung. Ein Container wird für den ganzen Testlauf geteilt. Fast alle Tests brauchen
Keycloak nicht: Sie simulieren die Session-Anmeldung mit `oidcLogin()` (Fachmodule:
`TestHaushalt.anmeldung()`), alle Zugriffe auf Keycloak sind Mocks. `jwt()` passt nicht, weil das
Backend keine Bearer-Tokens annimmt. Nur die Tests mit `@KeycloakTest` laufen gegen einen echten
Keycloak (siehe unten). `ModularityTests` prüft die Modulstruktur
mit Spring Modulith und schreibt die [Modul-Dokumentation](#module).

### Aufbau der Tests

Jede abweichende Konfiguration (eigene `@MockitoBean`s, Properties, Profile) erzeugt einen
eigenen Spring-Kontext und verlangsamt den Build. Daher gibt es zwei Annotationen
(unter `src/test`, Paket `de.bochmann.haushaltsbuch`):

| Annotation         | Wofür                                              | Kontext                         |
|--------------------|----------------------------------------------------|---------------------------------|
| `@IntegrationTest` | Web- und Security-Tests (MockMvc, Filterkette), modulübergreifende Abläufe | ganze Anwendung, ein gemeinsamer Kontext |
| `@ModuleTest`      | Fachlogik eines Moduls (Services, Repositories)    | nur das Modul der Testklasse und `shared` (`@ApplicationModuleTest`), einer je Modul |
| `@FachmodulTest`   | wie `@ModuleTest`, für Fachmodule mit Fach-Entities | wie `@ModuleTest`, `HaushaltAbfrage` als Mock |

`@IntegrationTest` setzt Profil `dev`, Testcontainers und MockMvc und ersetzt alle
Keycloak-Zugriffe:

- `Identitaetsanbieter` (Admin API), `KeycloakRealm` (Sitzungsdauer aus dem Realm, liefert vor jedem Test 10 Stunden)
  und `KeycloakTokenClient` (Token-Endpunkt) sind Mocks,
  `Anmeldung` ist ein Spy (arbeitet echt gegen den gemockten Token-Endpunkt, lässt sich aber
  mit `verify`/`doThrow` steuern).
- Der Health-Indikator `keycloakHealthIndicator` ist ein Mock und meldet vor jedem Test `UP` (`KeycloakErreichbar`).
- MockMvc baut ein eigenes `DispatcherServlet`, das nicht alle `spring.mvc.*`-Einstellungen übernimmt;
  `MockMvcWieImBetrieb` gleicht an, worauf Tests sich verlassen (`publish-request-handled-events`).
- Sessions liegen auch in Tests per Spring Session in der Datenbank und werden über das Cookie gefunden; eine
  `MockHttpSession` (`.session(...)`) sieht die Anwendung nicht. Tests mit echter Anmeldung über
  `POST /api/anmeldung` nehmen das Cookie mit `TestSitzung.aus(ergebnis)` und schicken es mit `.with(sitzung)`;
  Inhalt und Bestand der Session prüfen sie über das `SessionRepository` (`sitzung.attribut(...)`,
  `sitzung.beendet(...)`).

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

`@ModuleTest` startet nur die Beans des eigenen Moduls und von `shared`. `shared` ist ausdrücklich
eingebunden (`extraIncludes`), weil Spring Modulith sonst alle Beans außerhalb des Moduls entfernt,
auch `FachdatenConfig` (Auditing, Trennung der Haushalte) und das `Clock`-Bean. Greift das Modul auf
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

Dependabot (`.github/dependabot.yml`) öffnet Pull Requests für neue Versionen: Maven wöchentlich,
GitHub Actions und die Images aus `compose.yaml` und `betrieb/compose.yaml` monatlich. Major-Updates
von PostgreSQL sind ausgenommen, weil sie eine Datenmigration brauchen. Keycloak-Updates vor dem
Merge zusätzlich zu `@KeycloakTest` von Hand testen: die Migration einer bestehenden Instanz
(dev-Volume) mit Registrierung und Anmeldung.

Die Versionen von PostgreSQL und Keycloak stehen nur in den beiden Compose-Dateien. Die Tests lesen
ihr Image aus `compose.yaml` (`ComposeImages`), es gibt also für dev und Tests eine Version.
`betrieb/compose.yaml` muss dieselben Images haben; Dependabot ändert beide Dateien im selben PR,
und `ComposeImagesTests` schlägt fehl, wenn sie abweichen. Die Images von Backend und Frontend im
Betriebspaket setzt das Release, nicht Dependabot ([README](../README.md), Veröffentlichen).

## Testkonten

Für Prüfungen von Hand gegen das echte Backend legt ein Skript feste Konten mit passenden Verträgen an.
Backend und Keycloak müssen laufen, das Backend mit dem aktuellen Stand:

```bash
python3 scripts/testdaten.py                              # gegen http://localhost:8080
python3 scripts/testdaten.py --url http://localhost:8081  # anderer lokaler Port
```

Es braucht nur Python 3.9 oder neuer (das von macOS reicht) ohne Zusatzpakete und arbeitet über die öffentliche API. Beliebig oft ausführbar:
Neue Konten registriert es in beiden Schritten (Konto, dann Haushalt in EUR). Vorhandene Konten bleiben, fehlt ihnen
der Haushalt, richtet es ihn ein; ihre Verträge werden ersetzt (die IDs ändern sich also) und ihre Komponenten wieder
auf den Stand der Tabelle gesetzt, falls sie z.&nbsp;B. in den Einstellungen geändert wurden. Die Daten hängen vom
heutigen Tag ab; erneutes Ausführen bringt den Stand wieder in Ordnung. Die E2E-Tests der SPA nutzen diese
Konten nicht.

| Konto | Komponenten | Verträge |
|---|---|---|
| `testkonto.alles@example.org` | alle vier | alle Fälle unten, mehr als fünf anstehende Fristen |
| `testkonto.leer@example.org` | `VERTRAGSUEBERSICHT` | keine |
| `testkonto.ohne-fristen@example.org` | `VERTRAGSUEBERSICHT` | nur Verträge ohne anstehende Frist |
| `testkonto.nur-euro@example.org` | `VERTRAGSUEBERSICHT` | alle Fälle außer denen in Fremdwährung, damit das Skript die Summen der Übersicht nachrechnen kann |
| `testkonto.ohne-vertragsbereich@example.org` | `PORTFOLIO` | keine |

Passwort aller Konten: `Testkonto-1!`. Es gilt nur lokal und darf nirgends sonst verwendet werden. Das Skript
bricht ab, wenn der Host nicht `localhost`, `127.0.0.1` oder `::1` ist oder `/v3/api-docs` nicht antwortet (nur
im dev-Profil). Ein zweites Konto zeigt auch, dass Verträge eines fremden Haushalts mit 404 antworten.

**Fälle im Konto `alles`.** Der Fall steht jeweils in `anbieter`, die einzelnen Verträge nur im Skript:

- **Kündigungsart:** `KUENDIGEN_BIS` (dringend, nicht dringend; Laufzeitende am Monatsende, dann auch „kündigen
  bis“ am Monatsende; ohne Laufzeitende vom Beginn aus gezählt; monatliche Verlängerung, solange das Laufzeitende
  noch kommt), `MONATLICH_KUENDBAR`, `ENDET`,
  `KEINE_LAUFZEIT` (ohne Laufzeit, Laufzeitende ohne Verlängerung mit abgelaufener Frist), `NICHT_KUENDBAR`,
  `GEKUENDIGT`, `BEENDET` (`gekuendigtZum` vorbei, Verlängerung `KEINE` mit vergangenem Laufzeitende), `STORNIERT`.
- **Status:** `NICHT_BEGONNEN` (kündbar, schon gekündigt, gekündigt genau zum Beginn), `STORNIERT` (vor dem Beginn
  gekündigt, mit Einmalkosten), dazu `AKTIV`, `GEKUENDIGT` und `BEENDET`.
- **Preisliste:** frühere, aktuelle und angekündigte Preise, eine Erhöhung am letzten Vertragstag und ein beendeter
  Vertrag, dessen aktueller Preis der am letzten Tag ist.
- **Felder:** alle Zahlweisen, Kategorien und Zahlungswege; Frist keine, 0, 1 und 3 Monate; mit und ohne
  Bezeichnung; Höchstlängen; optionale Felder alle gefüllt und alle leer.
- **Beginn als Anker:** Beginn am 31. (Abbuchungen am 31. bzw. Monatsletzten; monatlich kündbar zum 30., im
  Februar zum Monatsletzten), Beginn heute (Kosten im Jahr nur ab heute), Erhöhung ab morgen mit monatlichen
  Abbuchungen danach (`kostenImJahrMitPrognose`; vom 30.12. an liegt keine Abbuchung mehr im Jahr, dann `false`). Ohne eigenen Beginn liegt er ein Jahr
  zurück im Raster von heute + 9 Tagen.
- **Anteil:** geteilte Verträge mit 50&nbsp;% und 33,3&nbsp;% sowie einer mit 100&nbsp;% (zählt wie ohne Anteil).
- **Fremdwährungen:** je ein Vertrag in USD und in ISK (ohne Nachkommastellen); die Übersicht rechnet sie mit den
  Kursen der EZB in EUR um, das Backend braucht dafür Internet.
- **Einmalkosten:** im laufenden Jahr, im Vorjahr und im nächsten Jahr (zählen nicht zu `einmalkostenImJahr`),
  einmal bei einem geteilten Vertrag.
- **Vergangene Erhöhungen:** ein Vertrag seit fünf Jahren mit jährlich +2&nbsp;%; das Speichern legt fünf
  automatische Preise an (100 → 110,40&nbsp;€), die Prognose rechnet darauf weiter (#159).
- **Preissteigerung:** in Prozent und als Betrag, in allen Rhythmen, mit vergangener „nächster Erhöhung“, bei einem
  geteilten Vertrag und zusammen mit einer angekündigten Erhöhung der Preisliste (`ANGEKUENDIGT` vor `PROGNOSE`, die
  Prognose rechnet vom angekündigten Preis weiter); bei einem gekündigten Vertrag (Prognose nur bis zum Ende), einem
  beendeten und einem stornierten (keine Prognose); einmal ohne Erinnerung ans Sonderkündigungsrecht.
- **Preisgarantie:** laufend bei Steigerung als Betrag und in Prozent, abgelaufen (ändert nichts).
- **Wiederaufnahme** (#166): über den Sommer gekündigt und wieder aufgenommen (eine Unterbrechung), nahtlos ohne
  Unterbrechung, wieder ab in 30 Tagen mit neuem Betrag (`UNTERBROCHEN`, `WIEDER_AB`), ein nicht kündbarer nach einer
  Trennung; dazu ein beendeter nicht kündbarer, der sich wieder aufnehmen lässt.

Für jeden Fall prüft das Skript `art`, `status`, `dringend`, `vertragsende`, die `art` der Preiszeilen, wo
angegeben `kuendigung.zum`, `kuendigung.kuendigenBis`, den aktuellen `betrag` und `kostenImJahr`,
`berechnet.einmalkosten`, die Prognosepreise (drei, am Vertragsende weniger) samt nächster Preisänderung (wo
angegeben mit Terminen und Beträgen, `kostenImJahrMitPrognose`), ob es `eigenerAnteil` und `wiederaufnahme` gibt und wie viele Unterbrechungen, in der Übersicht `hatAnteile`,
`hatNichtBegonnene`, `einmalkostenImJahr`, `umgerechnet`, `unvollstaendig`, `kursVom`, `laufendeVertraege` und
`kostenImJahrMitPrognose` (beide aus den Werten der Liste) und in Konten ohne Fremdwährung `kostenProMonat` und
`kostenImJahr` (aus `betrag`, `berechnet.kostenImJahr` und `anteilProzent` der Liste, wie das Backend erst die Summe
gerundet; umgerechnete Summen nicht, dafür bräuchte es die Kurse der EZB), und bricht bei einer Abweichung ab, ebenso wenn eine Feldvariante
(auch ein Rhythmus der Preissteigerung) fehlt oder ein vorhandenes Konto andere Komponenten hat. Am Ende gibt es je Konto
eine Tabelle aus. Es läuft nicht in der CI, weil es ein echtes Keycloak braucht.

**Nicht abgedeckt**, weil sich das nicht mit Testdaten herstellen lässt: Datenbank, Keycloak oder Backend nicht
erreichbar; Komponente zur Laufzeit abbestellt ([#3](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/3));
falsches Passwort, Feldfehler, Konflikt 409; gesperrtes Konto und Keycloak-Pflichtschritte; EZB nicht erreichbar
(`unvollstaendig`); ein Haushalt in einer anderen Währung als EUR.

## Arbeitsweise mit Git

Auf `main` wird nicht direkt committet. Jede Änderung entsteht auf einem eigenen Branch und
kommt per Pull Request nach `main`, sobald der Build grün ist.

- Branch-Namen: `feature/<kurzname>` für neue Funktionen, `fix/<kurzname>` für Fehlerbehebungen,
  `docs/<kurzname>` für reine Doku-Änderungen, `chore/<kurzname>` für Wartung (Abhängigkeiten,
  Konfiguration, Umbauten ohne neue Funktion). Gehört der Branch zu einem Issue, die Nummer
  voranstellen, z.&nbsp;B. `feature/14-haushalt`.
- Im Pull Request das Issue mit `Closes #<nummer>` verknüpfen, damit es beim Merge geschlossen wird.
- Issues entstehen über die Vorlagen in `.github/ISSUE_TEMPLATE/` (Aufgabe, Fehler), jedes mit „Fertig, wenn“;
  auch ein per `gh issue create` angelegtes Issue folgt ihrer Gliederung. Die Aufgabe setzt kein Label, der Fehler `bug`.
- Die PR-Vorlage (`.github/pull_request_template.md`) fragt nur, was die CI nicht prüft (ADR, Migrationen,
  Testdaten, Frontend-PR, Doku).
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
  (`docs/module`, `docs/openapi.json`, `docs/datenmodell.md`) committet ist; am Ende eine Übersicht mit den
  fehlgeschlagenen Tests, die Ausgabe liegt in `target/pruefen/`. Setzt `JAVA_HOME` (unter macOS über
  `/usr/libexec/java_home -v 25`) und unter Linux `DOCKER_HOST`, wenn sie fehlen. Maven-Argumente nach `--`, z.&nbsp;B. `-- -Dtest='Vertrag*'`.
- **`scripts/pr-anlegen.sh [-x <stichwort>]… <datei>`:** pusht den Branch und legt den PR an: Label nach
  Präfix, Milestone aus dem Issue (sonst `-m`), `Closes #<n>`, die Checkliste der Vorlage mit den per `-x`
  abgehakten Punkten. Die Datei enthält den Text für „Worum geht es?“; `--trocken` zeigt nur, was
  entstünde.
- **`scripts/ci-fehler.sh [<pr>|<branch>]`:** woran die CI gescheitert ist, z.&nbsp;B. bei einem
  Dependabot-PR: je fehlgeschlagenem Job der Schritt und nur die aussagekräftigen Zeilen (fehlgeschlagene
  Tests mit Meldung, Compiler- und GitHub-Fehler), ohne die Stacktraces, die Tests absichtlich ins Log
  schreiben. `-l <lauf-id>` wertet einen bestimmten Lauf aus; das ganze Log liegt in `target/ci-fehler/`.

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
„Umgebung stoppen“ für PostgreSQL und Keycloak aus `compose.yaml` sowie Maven-Aufrufe für Build, Tests,
Dependency-Checks, Image-Build und Flyway). „Run Backend“ startet die Umgebung nicht mit, damit sich das
Backend neu starten lässt, ohne dass die Datenbank neu startet. Die Konfigurationen enthalten die lokalen
Dev-Werte (DB `haushaltsbuch` auf `localhost:5432`, Podman-Socket unter `/run/user/1000`) und müssen auf
anderen Rechnern ggf. angepasst werden; unter macOS den Eintrag `DOCKER_HOST` aus „verify“ und „build-image“
entfernen (siehe [README](../README.md), Hinweis für Podman). `flyway:info` / `flyway:validate` arbeiten direkt gegen die
lokale Datenbank; die Migration selbst führt Spring Boot beim Start aus.

„Run Backend“ führt vor dem Start `generate-resources` mit Maven aus. IntelliJs eigener Build
erzeugt `META-INF/build-info.properties` und `git.properties` nicht, ohne sie nennt
`/actuator/info` weder Version noch Commit.
