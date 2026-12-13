# Glossar

Legt für jeden Fachbegriff fest, wie er in Code, API und Datenbank heißt, damit Backend, SPA und Doku dieselben
Wörter verwenden. Es gilt: **ein Begriff, ein Name.** Die Bedeutung steht hier in einem Satz; Regeln und Einzelheiten
stehen im verlinkten Abschnitt, nicht hier. Ein neuer Fachbegriff kommt erst hierher, dann in den Code
([Namen und Sprache](entwicklung.md#namen-und-sprache)).

Spalten: **Code** sind Klassen, Enums und Pakete (ohne `de.bochmann.haushaltsbuch`), **API** Pfade, Felder,
Schemas und Codes, **Tabelle** Tabellen und Spalten ([Datenmodell](datenmodell.md)). „–“: gibt es dort nicht.

## Haushalt und Zugang

| Begriff | Bedeutung | Code | API | Tabelle |
|---|---|---|---|---|
| Haushalt | Besitzer aller Fachdaten, gemeinsam geführt von seinen Mitgliedern ([Haushalte](entwicklung.md#haushalte)) | `haushalt.Haushalt`, Modul `haushalt` | `/api/haushalt`, `HaushaltAntwort` | `haushalt`, in Fachtabellen `haushalt_id` |
| Mitglied | Nutzer, der zu einem Haushalt gehört; vorerst genau einer je Haushalt | `Haushalt.mitglieder` | – | `haushalt_mitglied` |
| Haushaltswährung | Währung des Haushalts: Vorbelegung neuer Fachobjekte und Zielwährung der Summen ([Geldbeträge und Datum](api.md#geldbeträge-und-datum)) | `Haushalt.getWaehrung()`, `HaushaltKontext.waehrung()` | `waehrung` am Haushalt, `PUT /api/haushalt/waehrung` | `haushalt.waehrung` |
| Komponente | Buchbarer Fachbereich des Haushalts, entspricht einem Fachmodul und gibt dessen API-Pfad frei ([Komponenten](api.md#komponenten)) | `shared.Komponente` | `komponenten`, `PUT /api/haushalt/komponenten` | `haushalt_komponente` |
| Nutzer | Datensatz einer Person im Backend, nur mit ihrer Keycloak-ID; Name und E-Mail stehen im Konto | `nutzer.konto.Nutzer`, `@NutzerId UUID`, `AngemeldeterNutzer` | `/api/nutzer/ich` | `nutzer`, `haushalt_mitglied.nutzer_id` |
| Konto, Nutzerkonto | Zugang in Keycloak mit E-Mail, Name und Passwort ([Konto löschen](api.md#konto-löschen)) | `anmeldung.Identitaetsanbieter`, Paket `nutzer.konto` | `POST /api/nutzer/ich/loeschung`, `kontoGeloescht`, `KONTO_UNVOLLSTAENDIG` | – (Keycloak) |
| Registrierung | Zwei Schritte: Konto und Nutzer anlegen, dann den Haushalt einrichten ([Registrierung](api.md#registrierung)) | `nutzer.registrierung` | `POST /api/registrierung`, dann `POST /api/haushalt` | – |
| Anmeldung | Mit E-Mail und Passwort eine Sitzung beginnen ([Anmeldung und Zugriffsschutz](api.md#anmeldung-und-zugriffsschutz)) | `anmeldung.Anmeldung`, `Sitzungsanmeldung` | `POST /api/anmeldung`, `POST /api/abmeldung` | – |
| Sitzung | Die Anmeldung aus Sicht des Nutzers; besteht aus Session und SSO-Sitzung und endet mit der kürzeren ([Sitzung](api.md#sitzung)) | Paket `anmeldung.sitzung`, `KeycloakSitzung` | `POST /api/sitzung/verlaengern`, Header `Sitzung-Rest`, `Sitzung-Max-Rest` | – |
| Session | HTTP-Session im Backend (Spring Session JDBC) mit dem Refresh Token von Keycloak | `SitzungsspeicherConfig` | Cookie `SESSION` | `spring_session`, `spring_session_attributes` |
| SSO-Sitzung | Sitzung in Keycloak, begrenzt durch *SSO Session Idle* und *SSO Session Max* ([Sitzungsdauer](betrieb.md#sitzungsdauer)) | `KeycloakRealm` | – | – (Keycloak) |
| Passwortrichtlinie | Regeln für Passwörter, festgelegt im Realm von Keycloak ([Passwortrichtlinie](api.md#passwortrichtlinie)) | `anmeldung.Passwortregel`, `KeycloakPasswortrichtlinie` | `GET /api/nutzer/passwortrichtlinie`, `PasswortrichtlinieAntwort` | – (Keycloak) |

## Querschnitt

| Begriff | Bedeutung | Code | API | Tabelle |
|---|---|---|---|---|
| Fachmodul | Modul mit Fachdaten eines Haushalts und einer Komponente; in der Oberfläche „Bereich“ ([Aufbau eines Fachmoduls](entwicklung.md#aufbau-eines-fachmoduls)) | `vertraege`, `finanzen`, `versorgung`, `portfolio` | `/api/<modul>/**`, Dokument `docs/api/<modul>.md` | Präfix `<modul>` im Namen der Migration |
| Fachobjekt | Ein Objekt der Fachdaten aus Sicht der API, z.&nbsp;B. ein Vertrag ([Fachendpunkte](api.md#fachendpunkte)) | `<Objekt>Anfrage`, `<Objekt>Aenderung`, `<Objekt>Antwort` | `id`, `version` | – |
| Fach-Entity | Das gespeicherte Fachobjekt, getrennt nach Haushalt ([Trennung der Haushalte](entwicklung.md#trennung-der-haushalte)) | `shared.fachdaten.FachEntity` | – | Fachtabelle mit `haushalt_id` |
| Aggregat | Fach-Entity mit ihren Teilen, die nur über sie geladen und geändert werden (z.&nbsp;B. Vertrag mit Preisen) | Entity mit `@ElementCollection` | – | Tabelle mit Kindtabellen (`vertrag_preis` …) |
| Aggregatregel | Regel über mehrere Felder eines Aggregats, geprüft bei jedem Speichern ([Aggregatregeln](entwicklung.md#aggregatregeln)) | `regelverstoesse()`, `Vertragsregeln`, `shared.fehler.Verstoss` | Feldfehler mit dem Namen der Regel, z.&nbsp;B. `LaufzeitendeNachBeginn` | `CHECK` als letzte Absicherung |
| Feldregel | Regel an einem einzelnen Feld einer Anfrage ([Feldregeln](api.md#feldregeln)) | Bean-Validation-Annotation am DTO | `x-regeln`, Feldfehler `NotNull`, `Size` … | – |
| Fehlercode | Kennung eines Fehlers, nach der die SPA ihren Text wählt; ein Code, eine Bedeutung ([Fehlerantworten](api.md#fehlerantworten)) | `Probleme.problem(…)`, `@Fehlerantwort` | `code` (Antwort in `GROSSBUCHSTABEN`, Feldfehler in PascalCase) | – |
| Version | Zähler für die Konflikterkennung bei gleichzeitigen Änderungen ([Fachendpunkte](api.md#fachendpunkte)) | `VersionierteEntity`, `versionPruefen` | `version`, `KONFLIKT` | Spalte `version` |
| Betrag | Geldwert; innerhalb eines Fachobjekts eine reine Zahl, außerhalb mit Währung ([Geldbeträge und Datum](api.md#geldbeträge-und-datum)) | `BigDecimal`, `shared.geld.Betrag` | Zahl, Schema `Betrag` (`wert`, `waehrung`) | `numeric(19,2)` |
| Währung | ISO-Code, einmal je Fachobjekt und Haushalt | `shared.geld.Waehrung` | `waehrung`, Schema `Waehrung`, `ErlaubteWaehrung` | Spalte `waehrung` |
| Wechselkurs | Referenzkurs der EZB für einen Tag, mit dem Summen in die Haushaltswährung umgerechnet werden ([Wechselkurse](api.md#wechselkurse)) | `shared.wechselkurse.Wechselkurse`, `Kurs` | `/actuator/health/wechselkurse`, `umgerechnet`, `kursVom` | – (nur im Cache) |

## Verträge

Bedeutung und Regeln: [`api/vertraege.md`](api/vertraege.md).

| Begriff | Bedeutung | Code | API | Tabelle |
|---|---|---|---|---|
| Vertrag | Laufender Vertrag des Haushalts mit Preisen, Laufzeit und Kündigung ([Vertrag anlegen](api/vertraege.md#vertrag-anlegen)) | `vertraege.vertrag.Vertrag` | `/api/vertraege`, `VertragAntwort` | `vertrag` |
| Vertragskategorie | Kategorie eines Vertrags, Standard oder eigene des Haushalts ([Kategorien](api/vertraege.md#kategorien)) | `VertragKategorie` | `GET /api/vertraege/kategorien`, `kategorieId`, `schluessel` | `vertrag_kategorie` |
| Preis | Betrag je Abbuchung ab einem Tag ([Preise](api/vertraege.md#preise)) | `VertragPreis`, `berechnung.preis.Preis` | `preise[]` (`gueltigAb`, `betrag`, `automatisch`), `betrag` = aktueller Preis | `vertrag_preis` |
| Preisliste | Alle Preise eines Vertrags nach `gueltigAb` sortiert | `Preisliste` | `preise[].art` (`FRUEHER`, `AKTUELL`, `ANGEKUENDIGT`) | – |
| angekündigter Preis | Eingetragener Preis nach dem aktuellen | `Preiszeilenart.ANGEKUENDIGT` | `art: "ANGEKUENDIGT"` | – |
| Preissteigerung | Regel, nach der ein Vertrag regelmäßig teurer wird ([Preissteigerung](api/vertraege.md#preissteigerung)) | `VertragPreissteigerung`, `berechnung.preis.Preissteigerung` | `preissteigerung` | `vertrag.preissteigerung_*` |
| fällige Stufe | Termin der Preissteigerung bis heute, als Preis gespeichert oder beim Lesen errechnet ([Fällige Stufen](api/vertraege.md#faellige-stufen)) | `Preisberechnung.faelligeStufen`, `Preisherkunft.AUTOMATISCH`, `ERRECHNET` | `automatisch: true`, `betragErrechnet`, `art: "ERRECHNET"` | `vertrag_preis.automatisch`, `vertrag.preissteigerung_betrachtet_bis` |
| Prognose | Die nächsten Preise aus der Preissteigerung nach heute, nicht gespeichert ([Prognose](api/vertraege.md#prognose)) | `Preisprognose`, `Prognosepreis` | `prognose`, `kostenImJahrMitPrognose`, `art: "PROGNOSE"` | – |
| Preisgarantie | Bis zu diesem Tag erhöht die Preissteigerung nicht | `preisgarantieBis` | `preisgarantieBis` | `vertrag.preisgarantie_bis` |
| Einmalkosten | Einmalige Kosten eines Vertrags außerhalb der laufenden Kosten ([Einmalkosten](api/vertraege.md#einmalkosten)) | `VertragEinmalkosten`, `berechnung.kosten.Einmalkosten` | `einmalkosten`, `einmalkostenImJahr` | `vertrag_einmalkosten` |
| Anteil | Eigener Anteil in Prozent an einem geteilten Vertrag ([Antwort](api/vertraege.md#antwort)) | `berechnung.kosten.Anteil` | `anteilProzent`, `eigenerAnteil`, `hatAnteile` | `vertrag.anteil_prozent` |
| Kündigung | Kündigung zum Tag `gekuendigtZum`, dazu der berechnete nächste Kündigungstermin ([Antwort](api/vertraege.md#antwort)) | `berechnung.laufzeit.Kuendigung` | `gekuendigtZum`, `berechnet.kuendigung` | `vertrag.gekuendigt_zum` |
| Kündigungsart | Was die SPA zur Kündigung zeigt, z.&nbsp;B. „kündigen bis“ oder „nicht kündbar“ | `Kuendigungsart` | `kuendigung.art` | – |
| Vertragsende | Letzter Vertragstag aus Kündigung oder Laufzeitende ohne Verlängerung | `Laufzeitberechnung.vertragsende` | `berechnet.vertragsende` | – (berechnet) |
| Unterbrechung | Zeit zwischen Vertragsende und Wiederaufnahme, in der nichts abgebucht wird ([Wieder aufnehmen](api/vertraege.md#wieder-aufnehmen)) | `VertragUnterbrechung`, `berechnung.laufzeit.Unterbrechung` | `unterbrechungen`, `unterbrechungIds`, `UNTERBROCHEN` | `vertrag_unterbrechung` |
| Wiederaufnahme | Einen gekündigten oder beendeten Vertrag fortsetzen, statt einen neuen anzulegen ([Wieder aufnehmen](api/vertraege.md#wieder-aufnehmen)) | `Vertrag.wiederaufnehmen`, `Wiederaufnahme`, `VertragWiederaufnahme` | `POST /api/vertraege/{id}/wiederaufnahme`, `berechnet.wiederaufnahme` | – |
| Vertragsübersicht | Die **Komponente** für Verträge, d.&nbsp;h. der Bereich „Verträge“ | `Komponente.VERTRAGSUEBERSICHT` | `VERTRAGSUEBERSICHT` | `haushalt_komponente.komponente` |
| Übersicht der Verträge | **Kennzahlen** über alle Verträge für Startseite und Seite „Verträge“ ([Übersicht der Verträge](api/vertraege.md#übersicht-der-verträge)) | `berechnung.uebersicht.Vertragsuebersicht`, `VertragsuebersichtAntwort` | `GET /api/vertraege/uebersicht` | – (berechnet) |

Die beiden letzten heißen im Code ähnlich, sind aber verschieden: Mit „Vertragsübersicht“ ist in der Doku immer die
Komponente gemeint, die Kennzahlen heißen „Übersicht der Verträge“. Codes und Pfade bleiben, wie sie sind.

## Geplante Module

Die Module haben noch keinen Code. Ihre Namen sind vorläufig und werden im ersten Issue des Moduls festgelegt;
bis dahin gibt es nur Modul, Komponente und API-Pfad.

| Begriff | Bedeutung | Code | API | Tabelle |
|---|---|---|---|---|
| Finanzübersicht | Komponente für ein oder mehrere Geldkonten des Haushalts mit ihren Buchungen | `Komponente.FINANZUEBERSICHT`, Modul `finanzen` | `FINANZUEBERSICHT`, `/api/finanzen/**` | – |
| Geldkonto (Arbeitstitel) | Konto, auf dem Geld liegt, auch Bargeld; nicht das Nutzerkonto | – | – | – |
| Buchung | Ein- oder Ausgabe auf einem Geldkonto | – | – | – |
| Versorgung | Komponente für Strom-, Gas- und Wasserverträge | `Komponente.VERSORGUNGSVERTRAEGE`, Modul `versorgung` | `VERSORGUNGSVERTRAEGE`, `/api/versorgung/**` | – |
| Versorgungsvertrag | Vertrag über Strom, Gas oder Wasser mit Abschlägen und Zählerständen; eigenständig, erscheint nicht unter den Verträgen | – | – | – |
| Abschlag | Regelmäßige Vorauszahlung auf einen Versorgungsvertrag | – | – | – |
| Zählerstand | Abgelesener Stand eines Zählers an einem Tag | – | – | – |
| Portfolio | Komponente für Depots mit ihren Positionen | `Komponente.PORTFOLIO`, Modul `portfolio` | `PORTFOLIO`, `/api/portfolio/**` | – |
| Depot | Sammlung von Wertpapieren bei einer Bank | – | – | – |
| Position | Bestand eines Wertpapiers in einem Depot | – | – | – |
| Kurs | Preis eines Wertpapiers an einem Tag; nicht der Wechselkurs | – | – | – |

## Nicht verwendete Wörter

| Nicht | Sondern | Anmerkung |
|---|---|---|
| Account, User | Konto, Nutzer | auch nicht in Namen von Methoden und Tests |
| Konto für ein Bankkonto | Geldkonto | „Konto“ ist immer das Nutzerkonto |
| Bereich im Code | Fachmodul, Komponente | „Bereich“ nur in der Oberfläche und in Texten über sie |
| Tenant | Haushalt | nur im Zusammenhang mit Hibernate-`@TenantId` (`HaushaltTenantResolver`) |
| Buchungen als Modul | `finanzen` | „Buchung“ bleibt der Begriff für eine Ein- oder Ausgabe |
| Vertragsübersicht für die Kennzahlen | Übersicht der Verträge | siehe [Verträge](#verträge) |
