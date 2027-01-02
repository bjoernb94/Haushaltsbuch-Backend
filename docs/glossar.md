# Glossar

Legt für jeden Fachbegriff fest, wie er in Code, API, Datenbank und SPA heißt, damit Backend, SPA und Doku dieselben
Wörter verwenden. Es gilt: **ein Begriff, ein Name.** Die Bedeutung steht hier in einem Satz; Regeln und Einzelheiten
stehen im verlinkten Abschnitt, nicht hier. Ein neuer Fachbegriff kommt erst hierher, dann in den Code
([Namen und Sprache](entwicklung.md#namen-und-sprache)).

Spalten: **Code** sind Klassen, Enums und Pakete (ohne `de.bochmann.haushaltsbuch`), **API** Pfade, Felder,
Schemas und Codes, **Tabelle** Tabellen und Spalten ([Datenmodell](datenmodell.md)), **SPA** Route, Ordner der SPA
(z.&nbsp;B. `features/vertraege`) und Titel in der Oberfläche (in „…“). „–“: gibt es dort nicht.

## Haushalt und Zugang

| Begriff | Bedeutung | Code | API | Tabelle | SPA |
|---|---|---|---|---|---|
| Haushalt | Besitzer aller Fachdaten, gemeinsam geführt von seinen Mitgliedern ([Haushalte](entwicklung.md#haushalte)) | `haushalt.Haushalt`, Modul `haushalt` | `/api/haushalt`, `HaushaltAntwort` | `haushalt`, in Fachtabellen `haushalt_id` | `core/haushalt` (`HaushaltZustand`), „Haushalt einrichten“ unter `/haushalt-einrichten` |
| Mitglied | Nutzer, der zu einem Haushalt gehört; vorerst genau einer je Haushalt | `Haushalt.mitglieder` | – | `haushalt_mitglied` | – |
| Haushaltswährung | Währung des Haushalts: Vorbelegung neuer Fachobjekte und Zielwährung der Summen ([Geldbeträge und Datum](api.md#geldbeträge-und-datum)) | `Haushalt.getWaehrung()`, `HaushaltKontext.waehrung()` | `waehrung` am Haushalt, `PUT /api/haushalt/waehrung` | `haushalt.waehrung` | `/einstellungen/waehrung`, `features/einstellungen/waehrung`, „Währung des Haushalts“ |
| Komponente | Was ein Haushalt bucht: entspricht einem Fachmodul und gibt dessen API-Pfad frei ([Komponenten](api.md#komponenten)) | `shared.Komponente` | `komponenten`, `PUT /api/haushalt/komponenten` | `haushalt_komponente` | `core/komponenten`, `/einstellungen/komponenten`, „Komponenten“; Titel je Komponente unter [Verträge](#verträge), [Finanzen](#finanzen) und [Geplante Module](#geplante-module) |
| Nutzer | Datensatz einer Person im Backend, nur mit ihrer Keycloak-ID; Name und E-Mail stehen im Konto | `nutzer.konto.Nutzer`, `@NutzerId UUID`, `AngemeldeterNutzer` | `/api/nutzer/ich` | `nutzer`, `haushalt_mitglied.nutzer_id` | – |
| Konto, Nutzerkonto | Zugang in Keycloak mit E-Mail, Name und Passwort ([Konto löschen](api.md#konto-löschen)); in `finanzen` meint „Konto-“ das Bankkonto, siehe [Finanzen](#finanzen) | `anmeldung.Identitaetsanbieter`, Paket `nutzer.konto` | `POST /api/nutzer/ich/loeschung`, `kontoGeloescht`, `KONTO_UNVOLLSTAENDIG` | – (Keycloak) | `/einstellungen/profil`, `features/einstellungen/profil`, „Profil“, „Konto löschen“ |
| Sprache | Sprache des Kontos für Oberfläche und Mails, BCP-47-Tag ([Profil](api.md#profil)) | `nutzer.konto.Sprache`, `ErlaubteSprache` | `sprache`, Schema `Sprache`, `PUT /api/nutzer/ich/sprache` | `nutzer.sprache` | „Sprache und Format“ in den Einstellungen |
| Format | Darstellung von Datum, Zahlen und Beträgen in den Clients, BCP-47-Tag; das Backend wertet es nicht aus ([Profil](api.md#profil)) | `nutzer.konto.Format`, `ErlaubtesFormat` | `format`, Schema `Format`, `PUT /api/nutzer/ich/format` | `nutzer.format` | „Sprache und Format“ in den Einstellungen |
| Datenexport | Kopie aller Daten eines Nutzers und seines Haushalts als ZIP per Mail ([Daten exportieren](api.md#daten-exportieren)) | `nutzer.export.Datenexport`, `shared.export.Exportquelle` | `/api/nutzer/ich/export`, `DatenexportAntwort`, `EXPORT_ZU_FRUEH` | `nutzer_datenexport` | – |
| Registrierung | Zwei Schritte: Konto und Nutzer anlegen, dann den Haushalt einrichten ([Registrierung](api.md#registrierung)) | `nutzer.registrierung` | `POST /api/registrierung`, dann `POST /api/haushalt` | – | `/registrierung`, `features/anmeldung/registrierung`, „Registrieren“; Schritt 2: `/haushalt-einrichten`, „Haushalt einrichten“ |
| Anmeldung | Mit E-Mail und Passwort eine Sitzung beginnen ([Anmeldung und Zugriffsschutz](api.md#anmeldung-und-zugriffsschutz)) | `anmeldung.Anmeldung`, `Sitzungsanmeldung` | `POST /api/anmeldung`, `POST /api/abmeldung` | – | `/login`, `features/anmeldung/login`, `core/auth`, „Anmelden“ |
| Sitzung | Die Anmeldung aus Sicht des Nutzers; besteht aus Session und SSO-Sitzung und endet mit der kürzeren ([Sitzung](api.md#sitzung)) | Paket `anmeldung.sitzung`, `KeycloakSitzung` | `POST /api/sitzung/verlaengern`, Header `Sitzung-Rest`, `Sitzung-Max-Rest` | – | `core/sitzung`, Dialoge in `shell/sitzung` |
| Session | HTTP-Session im Backend (Spring Session JDBC) mit dem Refresh Token von Keycloak | `SitzungsspeicherConfig` | Cookie `SESSION` | `spring_session`, `spring_session_attributes` | – |
| SSO-Sitzung | Sitzung in Keycloak, begrenzt durch *SSO Session Idle* und *SSO Session Max* ([Sitzungsdauer](betrieb.md#sitzungsdauer)) | `KeycloakRealm` | – | – (Keycloak) | – |
| Passwortrichtlinie | Regeln für Passwörter, festgelegt im Realm von Keycloak ([Passwortrichtlinie](api.md#passwortrichtlinie)) | `anmeldung.Passwortregel`, `KeycloakPasswortrichtlinie` | `GET /api/nutzer/passwortrichtlinie`, `PasswortrichtlinieAntwort` | – (Keycloak) | Regeln unter dem Passwortfeld bei „Registrieren“ |

## Querschnitt

| Begriff | Bedeutung | Code | API | Tabelle | SPA |
|---|---|---|---|---|---|
| Fachmodul | Modul mit Fachdaten eines Haushalts und einer Komponente; in der Oberfläche „Bereich“ ([Aufbau eines Fachmoduls](entwicklung.md#aufbau-eines-fachmoduls)) | `vertraege`, `finanzen`, `versorgung`, `portfolio` | `/api/<modul>/**`, Dokument `docs/api/<modul>.md` | Präfix `<modul>` im Namen der Migration | Ordner `features/<modul>` mit dem Namen des Moduls, Route `/<modul>`; in der Oberfläche „Bereich“ (siehe [Bereich](#bereich)) |
| Fachobjekt | Ein Objekt der Fachdaten aus Sicht der API, z.&nbsp;B. ein Vertrag ([Fachendpunkte](api.md#fachendpunkte)) | `<Objekt>Anfrage`, `<Objekt>Aenderung`, `<Objekt>Antwort` | `id`, `version` | – | – |
| Fach-Entity | Das gespeicherte Fachobjekt, getrennt nach Haushalt ([Trennung der Haushalte](entwicklung.md#trennung-der-haushalte)) | `shared.fachdaten.FachEntity` | – | Fachtabelle mit `haushalt_id` | – |
| Aggregat | Fach-Entity mit ihren Teilen, die nur über sie geladen und geändert werden (z.&nbsp;B. Vertrag mit Preisen) | Entity mit `@ElementCollection` | – | Tabelle mit Kindtabellen (`vertrag_preis` …) | – |
| Aggregatregel | Regel über mehrere Felder eines Aggregats, geprüft bei jedem Speichern ([Aggregatregeln](entwicklung.md#aggregatregeln)) | `regelverstoesse()`, `Vertragsregeln`, `shared.fehler.Verstoss` | Feldfehler mit dem Namen der Regel, z.&nbsp;B. `LaufzeitendeNachBeginn` | `CHECK` als letzte Absicherung | Text zum Feldfehler in `core/fehler` |
| Feldregel | Regel an einem einzelnen Feld einer Anfrage ([Feldregeln](api.md#feldregeln)) | Bean-Validation-Annotation am DTO | `x-regeln`, Feldfehler `NotNull`, `Size` … | – | `core/pruefung`, erzeugte Prüfregeln in `core/api` |
| Fehlercode | Kennung eines Fehlers, nach der die SPA ihren Text wählt; ein Code, eine Bedeutung ([Fehlerantworten](api.md#fehlerantworten)) | `Probleme.problem(…)`, `@Fehlerantwort` | `code` (Antwort in `GROSSBUCHSTABEN`, Feldfehler in PascalCase) | – | `core/fehler` |
| Version | Zähler für die Konflikterkennung bei gleichzeitigen Änderungen ([Fachendpunkte](api.md#fachendpunkte)) | `VersionierteEntity`, `versionPruefen` | `version`, `KONFLIKT` | Spalte `version` | – |
| Betrag | Geldwert; innerhalb eines Fachobjekts ein reiner Dezimalwert, außerhalb mit Währung ([Geldbeträge und Datum](api.md#geldbeträge-und-datum)) | `BigDecimal`, `shared.geld.Betrag`; in Anfragen `String` mit `Dezimalzahl` | Dezimal-String, Schema `Betrag` (`wert`, `waehrung`) | `numeric(19,2)` | Pipe `betrag` in `shared/format` |
| Währung | ISO-Code, einmal je Fachobjekt und Haushalt | `shared.geld.Waehrung` | `waehrung`, Schema `Waehrung`, `ErlaubteWaehrung` | Spalte `waehrung` | `core/waehrung` |
| Wechselkurs | Referenzkurs der EZB für einen Tag, mit dem Summen in die Haushaltswährung umgerechnet werden ([Wechselkurse](api.md#wechselkurse)) | `shared.wechselkurse.Wechselkurse`, `Kurs` | `/actuator/health/wechselkurse`, `umgerechnet`, `kursVom` | – (nur im Cache) | `core/systemstatus`, „Wechselkurse (EZB)“ unter `/einstellungen` |

## Verträge

Bedeutung und Regeln: [`api/vertraege.md`](api/vertraege.md).

| Begriff | Bedeutung | Code | API | Tabelle | SPA |
|---|---|---|---|---|---|
| Vertrag | Laufender Vertrag des Haushalts mit Preisen, Laufzeit und Kündigung ([Vertrag anlegen](api/vertraege.md#vertrag-anlegen)) | `vertraege.vertrag.Vertrag` | `/api/vertraege`, `VertragAntwort` | `vertrag` | `/vertraege`, `/vertraege/neu`, `/vertraege/:id`, „Vertrag bearbeiten“ |
| Vertragskategorie | Die Kategorie eines Vertrags aus dem [Kategorienkatalog](#kategorien), nur für Verträge erlaubte ([Kategorien](api/vertraege.md#kategorien)) | `vertraege.vertrag.ansicht.VertragKategorieAntwort` | `kategorieId`, `kategorie` | `vertrag.kategorie_id` | „Kategorie“ |
| Preis | Betrag je Abbuchung ab einem Tag ([Preise](api/vertraege.md#preise)) | `VertragPreis`, `berechnung.preis.Preis` | `preise[]` (`gueltigAb`, `betrag`, `automatisch`), `betrag` = aktueller Preis | `vertrag_preis` | „Preise“, `vertraege/details/vertrag-preise` |
| Preisliste | Alle Preise eines Vertrags nach `gueltigAb` sortiert | `Preisliste` | `preise[].art` (`FRUEHER`, `AKTUELL`, `ANGEKUENDIGT`) | – | `vertraege/formular/vertrag-preisliste` |
| Preiszeilen | Preisliste und fällige, noch nicht gespeicherte Stufen für die Anzeige, sortiert, genau eine aktuell ([Preiszeilen](api/vertraege.md#preiszeilen)) | `Preisberechnung#anzeigezeilen`, `Anzeigezeile` | `berechnet.preiszeilen[]` (`ab`, `betrag`, `art`, `automatisch`, `errechnet`) | – | `vertraege/details/vertrag-preise` |
| angekündigter Preis | Eingetragener Preis nach dem aktuellen | `Preiszeilenart.ANGEKUENDIGT` | `art: "ANGEKUENDIGT"` | – | „Angekündigt“ |
| Preissteigerung | Regel, nach der ein Vertrag regelmäßig teurer wird ([Preissteigerung](api/vertraege.md#preissteigerung)) | `VertragPreissteigerung`, `berechnung.preis.Preissteigerung` | `preissteigerung` | `vertrag.preissteigerung_*` | „Preissteigerung“, `vertraege/formular/vertrag-preissteigerung` |
| fällige Stufe | Termin der Preissteigerung bis heute, als Preis gespeichert oder beim Lesen errechnet ([Fällige Stufen](api/vertraege.md#faellige-stufen)) | `Preisberechnung.faelligeStufen`, `Preisherkunft.AUTOMATISCH`, `ERRECHNET` | `automatisch: true`, `betragErrechnet`, `errechnet: true`, `art: "ERRECHNET"` | `vertrag_preis.automatisch`, `vertrag.preissteigerung_betrachtet_bis` | – |
| Prognose | Die nächsten Preise aus der Preissteigerung nach heute, nicht gespeichert ([Prognose](api/vertraege.md#prognose)) | `Preisprognose`, `Prognosepreis` | `prognose`, `kostenImJahrMitPrognose`, `art: "PROGNOSE"` | – | „Prognose“ |
| Preisgarantie | Bis zu diesem Tag erhöht die Preissteigerung nicht | `preisgarantieBis` | `preisgarantieBis` | `vertrag.preisgarantie_bis` | „Preisgarantie bis“ |
| Einmalkosten | Einmalige Kosten eines Vertrags außerhalb der laufenden Kosten ([Einmalkosten](api/vertraege.md#einmalkosten)) | `VertragEinmalkosten`, `berechnung.kosten.Einmalkosten` | `einmalkosten`, `einmalkostenImJahr` | `vertrag_einmalkosten` | „Einmalkosten“, `vertraege/details/vertrag-einmalkosten` |
| Anteil | Eigener Anteil in Prozent an einem geteilten Vertrag ([Antwort](api/vertraege.md#antwort)) | `berechnung.kosten.Anteil` | `anteilProzent`, `eigenerAnteil`, `hatAnteile` | `vertrag.anteil_prozent` | „Mein Anteil“ |
| Kündigung | Kündigung zum Tag `gekuendigtZum`, dazu der berechnete nächste Kündigungstermin ([Antwort](api/vertraege.md#antwort)) | `berechnung.laufzeit.Kuendigung` | `gekuendigtZum`, `berechnet.kuendigung` | `vertrag.gekuendigt_zum` | „Laufzeit und Kündigung“, „Nächster Kündigungstermin“ |
| Kündigungsart | Was die SPA zur Kündigung zeigt, z.&nbsp;B. „kündigen bis“ oder „nicht kündbar“ | `Kuendigungsart` | `kuendigung.art` | – | Zeile „Kündigung“ in den Details eines Vertrags |
| Vertragsende | Letzter Vertragstag aus Kündigung oder Laufzeitende ohne Verlängerung | `Laufzeitberechnung.vertragsende` | `berechnet.vertragsende` | – (berechnet) | – |
| Unterbrechung | Zeit zwischen Vertragsende und Wiederaufnahme, in der nichts abgebucht wird ([Wieder aufnehmen](api/vertraege.md#wieder-aufnehmen)) | `VertragUnterbrechung`, `berechnung.laufzeit.Unterbrechung` | `unterbrechungen`, `unterbrechungIds`, `UNTERBROCHEN` | `vertrag_unterbrechung` | „Unterbrechungen“, `vertraege/details/vertrag-unterbrechungen` |
| Wiederaufnahme | Einen gekündigten oder beendeten Vertrag fortsetzen, statt einen neuen anzulegen ([Wieder aufnehmen](api/vertraege.md#wieder-aufnehmen)) | `Vertrag.wiederaufnehmen`, `Wiederaufnahme`, `VertragWiederaufnahme` | `POST /api/vertraege/{id}/wiederaufnahme`, `berechnet.wiederaufnahme` | – | `/vertraege/:id/wiederaufnehmen`, „Wieder aufnehmen“ |
| Vertragsübersicht | Die **Komponente** für Verträge, d.&nbsp;h. der Bereich „Verträge“ | `Komponente.VERTRAGSUEBERSICHT` | `VERTRAGSUEBERSICHT` | `haushalt_komponente.komponente` | `/vertraege`, `features/vertraege`; „Verträge“ überall in der Oberfläche (Hauptmenü, Haushalt einrichten, Startseite, Einstellungen) |
| Übersicht der Verträge | **Kennzahlen** über alle Verträge für Startseite und Seite „Verträge“ ([Übersicht der Verträge](api/vertraege.md#übersicht-der-verträge)) | `berechnung.uebersicht.Vertragsuebersicht`, `VertragsuebersichtAntwort` | `GET /api/vertraege/uebersicht` | – (berechnet) | Kachel in `vertraege/kachel` auf der Startseite, Kopf der Seite „Verträge“ |

Die beiden letzten heißen im Code ähnlich, sind aber verschieden: Mit „Vertragsübersicht“ ist in der Doku immer die
Komponente gemeint, die Kennzahlen heißen „Übersicht der Verträge“. Codes und Pfade bleiben, wie sie sind.

## Kategorien

Bedeutung und Regeln: [`api/kategorien.md`](api/kategorien.md).

| Begriff | Bedeutung | Code | API | Tabelle | SPA |
|---|---|---|---|---|---|
| Kategorienkatalog | Alle Kategorien eines Haushalts, gemeinsam für Verträge und Buchungen ([ADR 0057](entscheidungen/0057-ein-kategorienkatalog-je-haushalt.md)) | Modul `kategorien`, `kategorien.Kategorien` | `GET /api/kategorien` | `kategorie` | – |
| Kategorie | Eintrag im Katalog mit Art, Verwendung und Farbe ([Kategorien abrufen](api/kategorien.md#kategorien-abrufen)) | `kategorien.Kategorie`, `Kategorieangaben` | `KategorieAntwort`, `kategorieId` | `kategorie` | „Kategorie“ |
| Standardkategorie | Mitgelieferte Kategorie mit Schlüssel, die die SPA übersetzt; jeder Haushalt hat eine eigene Kopie ([Standardkategorien](api/kategorien.md#standardkategorien)) | `kategorien.KategorieSchluessel` | `schluessel`, Schema `KategorieSchluessel` | `kategorie.schluessel` | – |
| eigene Kategorie | Kategorie mit Namen: vom Haushalt angelegt oder eine umbenannte Standardkategorie ([Kategorie ändern](api/kategorien.md#kategorie-ändern)) | `KategorieService` | `name`, `KategorieAnfrage`, `KategorieAenderung` | `kategorie.name` | – |
| Kategorieart | Ausgabe, Einnahme oder Umbuchung: in welcher Summe die Kategorie zählt | `kategorien.Kategorieart` | `art`, Schema `Kategorieart` | `kategorie.art` | „Zwischen eigenen Konten“ für `UMBUCHUNG` |
| Verwendung | Wofür eine Kategorie gilt: Buchungen, Verträge oder beides | `Kategorie.isFuerBuchungen`, `isFuerVertraege` | `fuerBuchungen`, `fuerVertraege` | `kategorie.fuer_buchungen`, `kategorie.fuer_vertraege` | „Verwenden für“ |
| Kategoriefarbe | Farbe aus der festen Palette der SPA ([Farben](api/kategorien.md#farben)) | `kategorien.Kategoriefarbe` | `farbe`, Schema `Kategoriefarbe` | `kategorie.farbe` | `--app-kategorie-*` |
| ausgeblendet | Fehlt in der Auswahl neuer Zuordnungen, vorhandene bleiben | `Kategorie.isAusgeblendet` | `ausgeblendet` | `kategorie.ausgeblendet` | „Ausgeblendete“ |
| Nutzung | Wie viele Buchungen, Verträge und Regeln eine Kategorie nutzen, gezählt in dem, was der Nutzer sieht; jedes Fachmodul meldet seinen Teil | `kategorien.Kategorienutzung` | `nutzung`, `KategorienutzungAntwort` | – | Anzahlen in der Liste |
| Ersatzkategorie | Kategorie, zu der beim Löschen alles wechselt, was die gelöschte nutzt ([Kategorie löschen](api/kategorien.md#kategorie-löschen)) | `kategorien.KategorieErsetzt` | `ersatzId` | – | „Ersatzkategorie“ |
| Oberkategorie | Vorbereitet für Unterkategorien, noch ungenutzt | `Kategorie.getOberkategorieId` | – | `kategorie.oberkategorie_id` | – |

## Finanzen

In `finanzen` meint „Konto-“ als Wortteil in Code und SPA das Bankkonto (`Kontobezug`, `Kontoinhalt`, `Kontosalden`, `Kontoberechnung`,
`Kontoimport` …); das Nutzerkonto heißt dort immer „Nutzerkonto“. Die Namen bleiben so, eine Umbenennung stünde in keinem Verhältnis zum Aufwand.

Alle Begriffe des Abschnitts gibt es im Code: Bankkonten und Banken, Buchungen, Salden und Kontostand, die Kennzahlen und den Kontoimport mit
Vorschau und Übernahme. Bargeld und Kreditkarten gehören nicht zum Bankkonto und bekommen später einen eigenen Begriff.

| Begriff | Bedeutung | Code | API | Tabelle | SPA |
|---|---|---|---|---|---|
| Finanzübersicht | Die **Komponente** für die Bankkonten des Haushalts mit ihren Buchungen | `Komponente.FINANZUEBERSICHT`, Modul `finanzen` | `FINANZUEBERSICHT`, `/api/finanzen/**` | `haushalt_komponente.komponente` | `/finanzen`, `features/finanzen`; „Finanzübersicht“ überall in der Oberfläche, kurz „Finanzen“ in der Tab-Leiste |
| Bankkonto | Konto bei einer Bank mit IBAN, auf dem Geld des Haushalts liegt; nicht das Nutzerkonto | `Bankkonto` im Paket `bankkonto` | `/api/finanzen/bankkonten`, `BankkontoAntwort` | `bankkonto` | `/finanzen/konten/:id`, „Konto“; „Konto anlegen“ unter `/finanzen/konten/neu`, „Konto bearbeiten“ unter `/finanzen/konten/:id/bearbeiten` |
| Bank | Bank eines Bankkontos: eine bekannte aus dem Bankkatalog der Bibliothek Kontoauszug-Import oder eine andere mit eingegebenem Namen ([Banken](api/finanzen.md#banken)) | `finanzen.bank.Bank`, Katalog `finanzen.bank.Banken` | `/api/finanzen/banken`, `BankAntwort` (`schluessel`, `name`); beim Anlegen `bankSchluessel` oder `bankName` | `bankkonto.bank_schluessel`, `bankkonto.bank_name` | „Bank“, „Andere Bank …“ |
| Kontotyp | Art eines Bankkontos: Girokonto, Tagesgeld, Festgeld oder Sparkonto | `Kontotyp` | `kontotyp` (`GIROKONTO`, `TAGESGELD`, `FESTGELD`, `SPARKONTO`) | `bankkonto.kontotyp` | „Kontotyp“ |
| Zinssatz | Zinsen eines Bankkontos in Prozent pro Jahr, nur zur Dokumentation; nicht beim Girokonto | `Bankkonto.zinssatz` | `zinssatz` | `bankkonto.zinssatz` | „Zinssatz“ |
| Inhaber | Wem ein Bankkonto gehört: einem Mitglied oder dem ganzen Haushalt; bestimmt, wer es bearbeiten darf (`bearbeitbar`) | `Bankkonto.inhaber`, `SichtbareBankkonten.bearbeitbar` | `inhaberId`, `null` = gemeinsam; `inhaberVorname` (aus Keycloak), `bearbeitbar` | `bankkonto.inhaber_nutzer_id` | „Inhaber“, „Gemeinsam“, „Konto von Erika“ |
| Sichtbarkeit | Ob die anderen Mitglieder ein eigenes Bankkonto sehen; neue eigene sind privat, gemeinsame sehen alle | `Bankkonto.sichtbarFuerHaushalt` | `sichtbarFuerHaushalt` | `bankkonto.sichtbar_fuer_haushalt` | „Für den Haushalt sichtbar“, „Nur für dich sichtbar“ |
| Buchung | Ein- oder Ausgabe auf einem Bankkonto an einem Tag; der Betrag hat ein Vorzeichen, Ausgaben sind negativ | `finanzen.buchung.Buchung` | `/api/finanzen/bankkonten/{id}/buchungen`, `BuchungAntwort`, in der Liste `MonatsbuchungAntwort` | `buchung` | „Buchung erfassen“, „Buchung bearbeiten“ auf der Seite des Kontos |
| Richtung | Ob eine Buchung Geld bringt oder nimmt; der Betrag wird ohne Vorzeichen eingegeben | `Buchungsrichtung` | `richtung` (`AUSGABE`, `EINNAHME`), `betragMitVorzeichen` | – (Vorzeichen von `buchung.betrag`) | „Ausgabe“, „Einnahme“ |
| Herkunft | Woher eine Buchung kommt: aus einem Kontoauszug, von Hand erfasst oder berechnet | `finanzen.berechnung.Buchungsherkunft` | `herkunft` (`IMPORT`, `VON_HAND`, `ANFANGSBESTAND`, `AUSGLEICH`) | `buchung.herkunft` (nur `IMPORT`, `VON_HAND`) | „automatisch berechnet“ an Anfangsbestand und Ausgleich |
| Buchungskategorie | Die Kategorie einer Buchung aus dem [Kategorienkatalog](#kategorien), freiwillig; jede für Buchungen erlaubte, unabhängig von der Richtung. Gespeichert statt berechnet ([ADR 0058](entscheidungen/0058-kategoriezuordnung-an-der-buchung-speichern.md)) | `Buchung.kategorieId`, `finanzen.buchung.BuchungKategorieAntwort` | `kategorieId`, `kategorie` | `buchung.kategorie_id` | „Kategorie“, „Ohne Kategorie“ |
| Herkunft der Kategorie | Wer die Kategorie einer Buchung gesetzt hat: der Nutzer oder eine Regel; eine von Hand gewinnt gegen jede Regel. Nur mit Kategorie | `finanzen.buchung.Kategorieherkunft` | `kategorieHerkunft` (`VON_HAND`, `REGEL`) | `buchung.kategorie_herkunft` | – |
| offene Buchung | Gespeicherte Buchung ohne Kategorie; Regeln dürfen sie zuordnen | `Buchung.getKategorieId() == null` | `kategorie: null`, `kategorie=OHNE`, `anzahlOhneKategorie` | `buchung.kategorie_id IS NULL` | „Ohne Kategorie“, „Alle zuordnen“ |
| gemeinsames Zuordnen | Mehrere Buchungen eines Kontos in einem Schritt einer Kategorie zuordnen oder offen machen, mit dem Stand davor zum Zurücknehmen; nur die letzte je Konto ([ADR 0059](entscheidungen/0059-gemeinsames-zuordnen-rueckgaengig-im-backend.md)) | `finanzen.buchung.sammelzuordnung.Sammelzuordnung`, `SammelzuordnungService` | `PUT …/buchungen/kategorien`, `zuordnungId`, `…/zuruecknehmen` | `buchung_sammelzuordnung`, `buchung_sammelzuordnung_vorher` | Mehrfachauswahl, „Kategorie zuordnen“, „Rückgängig“ |
| Kategoriefilter | Grenzt die Buchungen eines Kontos auf eine Kategorie oder die offenen ein, ohne den Zeitraum zu ändern ([Buchungen auflisten](api/finanzen.md#buchungen-auflisten)) | `finanzen.buchung.Kategoriefilter` | Parameter `kategorie`, `alleMonate` | – | Auswahl „Alle Kategorien“ neben der Suche |
| Buchung von Hand | Vom Nutzer erfasste Buchung; zählt sofort im Kontostand mit, auch bevor ein Kontoauszug sie enthält | `Buchungsherkunft.VON_HAND` | `herkunft: "VON_HAND"`, Anzahl `buchungenVonHand` | `buchung.herkunft` | „von Hand erfasst“, „noch nicht im Auszug“, „+ 1 Buchung von Hand“ |
| Name laut Bank | Name einer Buchung aus dem Kontoauszug; bleibt, wenn der Nutzer einen eigenen vergibt | `Buchung.nameLautBank` | `nameLautBank` | `buchung.name_laut_bank` | „Name laut Bank“ |
| Angaben der Bank | Was die Bank außer Name und Verwendungszweck zu einer Buchung im Auszug nennt, jede freiwillig und nicht änderbar; sie kommen aus allen Dateien eines Imports, in denen die Buchung steht | `finanzen.buchung.Bankangaben` | `buchungstext`, `mandat`, `referenz`, `gegenIban` an der Buchung | `buchung.buchungstext`, `mandat`, `referenz`, `gegen_iban`; bis zur Übernahme in `kontoauszug_zeile` | – |
| Buchungstext | Art der Buchung, wie die Bank sie nennt, z.&nbsp;B. „Lastschrift“ oder „Gehalt/Rente“ | `Bankangaben.buchungstext` | `buchungstext` | `buchung.buchungstext` | – |
| Mandat | Mandatsreferenz einer SEPA-Lastschrift | `Bankangaben.mandat` | `mandat` | `buchung.mandat` | – |
| Referenz | Referenz der Buchung laut Bank, z.&nbsp;B. die Ende-zu-Ende-Referenz | `Bankangaben.referenz` | `referenz` | `buchung.referenz` | – |
| IBAN der Gegenseite | IBAN dessen, von dem das Geld kommt oder an den es geht; die ING nennt sie nicht | `Bankangaben.gegenIban` | `gegenIban` | `buchung.gegen_iban` | – |
| Vervollständigte Buchung | Buchung aus einem Auszug, die schon im Konto steht und an der ein erneuter Import leere Angaben der Bank füllt; vorhandene bleiben. Nicht zu verwechseln mit „Automatisch ergänzt“ (Anfangsbestand und Ausgleich in der Vorschau, `ergaenzt`) | `Uebernahmeplan.Vervollstaendigung`, `Buchung.bankangabenVervollstaendigen` | `vervollstaendigteBuchungen` | – | „Buchungen ergänzen“ |
| Kontostand | Anfangsbestand plus alle Buchungen eines Bankkontos; immer berechnet, nie eingetragen | `Kontowerte.kontostand` aus `finanzen.berechnung.Kontoberechnung` | `kontostand` (Schema `Betrag`) | – (berechnet) | „Kontostand“ |
| Saldo | Kontostand am Ende eines Tags, den ein Kontoauszug zu Beginn (Anfangssaldo, am Tag davor) oder am Ende (Endsaldo) nennt, oder vom Nutzer eingegeben: als Endsaldo im Import (Kontostand-Frage, Kontostand-Vergleich) oder vor der ersten Buchung; alle Salden eines Kontos in einer Tabelle ([ADR 0052](entscheidungen/0052-salden-in-einer-tabelle.md)) | `finanzen.saldo.Saldo` mit `Saldoart` (`ANFANGSSALDO`, `ENDSALDO`) und `Saldoquelle` (`AUSZUG`, `EINGABE`); bis zur Übernahme `finanzen.kontoimport.auszug.Kontoauszug.anfangssaldo`, `endsaldo`; in der Berechnung `finanzen.berechnung.Auszug` | – | `bankkonto_saldo`; bis zur Übernahme `kontoauszug.anfangssaldo`, `kontoauszug.endsaldo` | – |
| bekannter Kontostand | Der neueste Saldo eines Kontos; aus ihm wird der Anfangsbestand zurückgerechnet. Vom Nutzer eingegeben ist er der eingegebene Kontostand | `finanzen.saldo.Salden` aus der Fassade `finanzen.saldo.Kontosalden`, in der Berechnung `KontostandAm` | beim Erfassen `kontostandDavor`, am Konto `eingegebenerKontostand`, beim Ändern `kontostand` | `bankkonto_saldo` | „Kontostand vor dieser Buchung“, „Kontostand am …“ |
| Kontostand laut Auszug | Kontostand am Ende des Stands, wie ihn die Auszüge ergeben: ohne Buchungen von Hand, die in keinem Auszug stehen. In der Vorschau zählen die Auszüge des Imports mit; der Unterschied zum Kontostand danach sind die behaltenen Buchungen von Hand | `finanzen.berechnung.Kontoberechnung.standLautAuszuegen` | `kontostandLautAuszug` am Konto und in der Vorschau, beim Vergleich `kontostand.berechnet`; der Unterschied in `abweichungVomAuszug` (`AbweichungVomAuszugAntwort`) | – (berechnet) | „Kontostand laut letztem Auszug“, Info-Knopf an „Kontostand danach“ |
| Abweichung vom Auszug | Die Buchungen von Hand, um die der Kontostand vom Kontostand laut Auszug abweicht: bis zum Stand (in keinem Auszug) und danach | `finanzen.berechnung.AbweichungVomAuszug`, `Kontoberechnung.abweichungVomAuszug` | `abweichungVomAuszug` am Konto (`KontoAbweichungVomAuszugAntwort`: `nichtImAuszug`, `vonHandNachStand`) | – (berechnet) | Info-Knopf am Kontostand |
| Anfangsbestand | Berechnete Buchung vor der ersten Buchung, die alles davor enthält; keine Ein- oder Ausgabe | `Buchungsherkunft.ANFANGSBESTAND`, `Kontowerte.anfangsbestand` | `herkunft: "ANFANGSBESTAND"` | – (berechnet) | „Anfangsbestand“ |
| erster Buchungstag | Frühester Tag einer neuen Buchung: der Tag nach dem Anfangsbestand | `Kontowerte.ersterBuchungstag` | `ersterBuchungstag` | – (berechnet) | „Bitte wähle ein Datum ab dem …“ |
| Buchungsstand | Zähler am Bankkonto, der mit jeder Änderung an Buchungen, Salden und Importen steigt; nicht die `version` | `Bankkonto.buchungsstand` | `buchungsstand` | `bankkonto.buchungsstand` | – |
| Ausgleich | Berechnete Buchung, die den Unterschied zwischen einem Saldo und den Buchungen davor ausgleicht: eine Lücke zwischen zwei Kontoauszügen, ein anderer eingegebener Kontostand oder eine Datei, die nicht zu ihren Buchungen passt; keine Ein- oder Ausgabe | `Buchungsherkunft.AUSGLEICH`, `finanzen.berechnung.Ausgleich`, `Kontowerte.ausgleiche` | `herkunft: "AUSGLEICH"` | – (berechnet) | „Ausgleich“ mit Monat und Jahr |
| fehlender Zeitraum | Tage zwischen zwei Kontoauszügen, für die Daten fehlen: bei Salden auf beiden Seiten, wenn sie abweichen, sonst die ganzen leeren Monate ([Kontostand](api/finanzen.md#kontostand)) | `Kontowerte.fehlendeZeitraeume` | `fehltVon`, `fehltBis` | – (berechnet) | „Daten vom … bis … fehlen“ |
| Monatssumme | Summe der Ein- und Ausgaben eines Monats in der Liste der Buchungen, ab zwei Buchungen; ohne Anfangsbestand und Ausgleich ([Buchungen auflisten](api/finanzen.md#buchungen-auflisten)) | `finanzen.buchung.ansicht.Buchungsliste`, `BuchungsmonatAntwort` | `monate[].summe` | – (berechnet) | Betrag im Kopf des Monats |
| Kennzeichen | Label einer Buchung in der Liste: von Hand erfasst, noch nicht im Auszug oder automatisch berechnet | `Buchungskennzeichen` | `kennzeichen` (`VON_HAND_ERFASST`, `NOCH_NICHT_IM_AUSZUG`, `AUTOMATISCH_BERECHNET`) | – (berechnet) | „von Hand erfasst“, „noch nicht im Auszug“, „automatisch berechnet“ |
| Berechnungsgrund | Woraus ein Anfangsbestand oder Ausgleich berechnet ist, für den Info-Knopf ([Berechnete Buchungen](api/finanzen.md#berechnete-buchungen)) | `Berechnungsgrund`, `BerechneteBuchungAntwort` | `berechnung.grund` | – (berechnet) | Info-Knopf am Label „automatisch berechnet“ |
| Stand | Tag, bis zu dem der letzte Kontoauszug eines Bankkontos reicht; nicht der Tag des Imports | `Kontowerte.stand` (`LocalDate`) | `stand` | – (berechnet) | „Stand: …“ |
| Hinweis auf alten Auszug | Seit dem Stand sind mehr Tage vergangen, als der Kontotyp erlaubt: 35 beim Girokonto, 100 bei Tagesgeld und Sparkonto, beim Festgeld nie | `Kontotyp.tageOhneNeuenAuszug` | `tageOhneNeuenAuszug` | – (berechnet) | „Seit 104 Tagen kein neuer Auszug“ |
| Kennzahlen der Finanzübersicht | Summen über alle sichtbaren Bankkonten in der Haushaltswährung: Gesamtsaldo, Girokonten, Erspartes (Tagesgeld, Festgeld, Sparkonten) und Veränderung im Monat ([Kennzahlen](api/finanzen.md#kennzahlen)) | `finanzen.bankkonto.kennzahlen.Finanzuebersicht`, umgerechnet mit `Umrechnung`, `FinanzuebersichtAntwort` | `GET /api/finanzen/uebersicht` (`gesamtsaldo`, `girokonten`, `erspartes`, `veraenderung`) | – (berechnet) | Kopf der Finanzübersicht, „Gesamtsaldo“, „Girokonten“, „Erspartes“, „Veränderung 12/2026“; Kachel auf der Startseite |
| Einnahmen und Ausgaben im Monat | Buchungen über 0 und unter 0 in einem Kalendermonat, im laufenden bis heute, aus Auszügen und von Hand, ohne Anfangsbestand und Ausgleich ([Buchungen auflisten](api/finanzen.md#buchungen-auflisten)) | `finanzen.berechnung.Monatsbilanz`, `BuchungsmonatAntwort`, für die Finanzübersicht `Kontoauswertung.aktuellerMonat` | `monate[].einnahmen`, `monate[].ausgaben` | – (berechnet) | „Einnahmen 12/2026“, „Ausgaben 12/2026“ |
| Monatswahl | Welche Monate sich auf der Kontoseite wählen lassen: vom ältesten mit einem Eintrag bis zum laufenden, dazu die Monate mit Einträgen ([Buchungen auflisten](api/finanzen.md#buchungen-auflisten)) | `finanzen.buchung.ansicht.Buchungsliste.Monatswahl` | `ersterMonat`, `letzterMonat`, `laufenderMonat`, `monateMitBuchungen` | – (berechnet) | Monatswahl über der Liste |
| Auslassungsgrund | Warum ein Konto mit Buchungen nicht in der Veränderung im Monat zählt: Festgeld oder alter Auszug ([Kennzahlen](api/finanzen.md#kennzahlen)) | `finanzen.bankkonto.kennzahlen.Auslassungsgrund`, `Finanzuebersicht.Ausgelassen` | `ausgelasseneKonten[].grund` (`FESTGELD`, `ALTER_AUSZUG`) | – (berechnet) | Info-Knopf an „Veränderung 12/2026“ |
| Zwischensumme | Summe der Kontostände einer Bank in der Haushaltswährung, ab zwei Konten mit Buchungen | `Finanzuebersicht.zwischensumme` | `zwischensumme` in `GET /api/finanzen/bankkonten` | – (berechnet) | Betrag im Kopf der Bank |
| Kontoauszug | Eine gelesene Datei (PDF und CSV, XML nach CAMT.053 geplant) eines Bankkontos mit Zeitraum und Salden; nach der Übernahme nur noch der Zeitraum, die Salden stehen am Konto | `finanzen.kontoimport.auszug.Kontoauszug`, gelesen `GelesenerAuszug`, übernommen `finanzen.saldo.UebernommenerAuszug` | am Konto `abgedeckteZeitraeume` | `kontoauszug` | „Kontoauszüge importieren“ |
| Zuordnung zum Auszug | In welchen Kontoauszügen eine Buchung aus dem Import steht, auch mehreren | `Buchung.kontoauszuege` | – | `buchung_kontoauszug` | – |
| Übernahme | Speichert, was die Vorschau eines Imports zeigt: Buchungen, Salden, Zuordnungen; danach ist der Import `UEBERNOMMEN` | `KontoimportService.uebernehmen`, `finanzen.kontoimport.vorschau.Uebernahmeplan`, `finanzen.kontoimport.bearbeitung.Importuebernahme`, `finanzen.buchung.Buchungsuebernahme`, `Kontosalden.auszuegeUebernehmen` | `/api/finanzen/importe/{id}/uebernahme`, `KontoimportUebernahme`, `KontoimportUebernahmeAntwort` | – | „1.210 Buchungen importieren“ |
| ursprüngliche Angaben | Tag, Name und Verwendungszweck einer Buchung von Hand, bevor sie beim Import mit einer aus dem Auszug zusammengeführt wurde; das Löschen des Imports stellt sie wieder her (IL-4) | `Buchung.urspruenglichesDatum`, `urspruenglicherName`, `urspruenglicherVerwendungszweck` | – | `buchung.urspruengliches_datum`, `urspruenglicher_name`, `urspruenglicher_verwendungszweck` | – |
| Import löschen | Nimmt einen übernommenen Import als Ganzes zurück: Buchungen, die in keinem anderen Import stehen, und die Salden seiner Auszüge fallen weg, zusammengeführte Buchungen von Hand haben ihre ursprünglichen Angaben zurück ([ADR 0053](entscheidungen/0053-import-als-ganzes-loeschen.md)) | `finanzen.buchung.Buchungsruecknahme`, `KontoimportService.verwerfen` | `DELETE /api/finanzen/importe/{id}`, Rückfrage `/api/finanzen/importe/{id}/loeschvorschau` (`KontoimportLoeschvorschauAntwort`), Liste `/api/finanzen/bankkonten/{bankkontoId}/importe` (`UebernommenerImportAntwort`) | `kontoimport.uebernommen_am` | „Importe“, „Import vom 20.12.2026 löschen?“ |
| Auszugszeile | Eine Buchung, wie sie im Kontoauszug steht, bevor sie übernommen ist | `finanzen.kontoimport.auszug.Auszugszeile` | – (in der Vorschau) | `kontoauszug_zeile` | – |
| Kontoimport | Kontoauszüge eines Bankkontos hochladen, lesen und nach Bestätigung als Buchungen übernehmen; höchstens einer je Konto offen | `finanzen.kontoimport.Kontoimport`, Zustand `finanzen.bankkonto.inhalt.Importzustand` (`HOCHLADEN`, `LESEN`, `PRUEFEN`, `FEHLGESCHLAGEN`, `UEBERNOMMEN`) | `/api/finanzen/importe`, `KontoimportAntwort`, am Konto `offenerImport` | `kontoimport` | `/finanzen/import`, „Kontoauszüge importieren“, kurz „Importieren“; Liste „Importe“ in „Konto bearbeiten“ |
| Kontoimport-Datei | Eine hochgeladene Datei eines Kontoimports, mit Name, Größe, Prüfsumme und Ergebnis des Lesens | `finanzen.kontoimport.KontoimportDatei`, Inhalt `Dateiinhalt` | `dateien[]` in `KontoimportAntwort` | `kontoimport_datei`, Inhalt `kontoimport_dateiinhalt` | „Dateien“, „1 von 3 Dateien gelesen“ |
| Dateiergebnis | Was das Lesen einer Datei ergab: gelesen oder warum sie ausgelassen ist | `finanzen.kontoimport.Dateiergebnis` | `ergebnis` (`GELESEN`, `NICHT_LESBAR`, `ZU_UMFANGREICH`, `PASSWORT`, `UNBEKANNTES_FORMAT`, `ANDERE_WAEHRUNG`, `ANDERES_KONTO`) | `kontoimport_datei.ergebnis` | „ausgelassen“ mit Grund |
| Vorschau | Ergebnis eines gelesenen Kontoimports, das der Nutzer prüft, bevor eine Buchung gespeichert wird | `finanzen.kontoimport.ansicht.KontoimportVorschau`, berechnet in `finanzen.kontoimport.vorschau.Vorschauberechnung`, Zustand `PRUEFEN` | `/api/finanzen/importe/{id}/vorschau`, `KontoimportVorschauAntwort` | – (berechnet) | „Import prüfen“ |
| Entscheidungen | Eingaben des Nutzers in der Vorschau, gespeichert bis zur Übernahme; die Antwort zum Kontostand nur, bis sich die Dateien ändern | `Kontoimport.entscheiden`, `finanzen.kontoimport.Vorschaueingaben` | `/api/finanzen/importe/{id}/entscheidungen`, `KontoimportEntscheidungen` | `kontoimport.kontostand_antwort`, `kontoimport.kontostand_betrag`, `kontoimport_dateiauswahl`, `kontoimport_einzelauswahl`, `kontoimport_nicht_gefunden` | – |
| Kontostand-Frage | Frage der Vorschau nach dem Kontostand, wenn keine Datei einen Saldo hat und keiner bekannt ist (KS-3) | `Kontostandfrageart.FRAGE` | `kontostand.art: "FRAGE"`, `kontostandBetrag` | – | „Wie viel Geld war auf dem Konto?“ |
| Kontostand-Vergleich | Frage der Vorschau, ob der berechnete Kontostand stimmt, wenn eine neuere Datei keinen Saldo hat (KS-13) | `Kontostandfrageart.VERGLEICH`, Antwort `finanzen.kontoimport.Kontostandbestaetigung` | `kontostand.art: "VERGLEICH"`, `kontostandAntwort` (`JA`, `NEIN`) | `kontoimport.kontostand_antwort` | „Waren am … auf dem Konto?“ |
| Dublette | Gelesene Buchung, die wohl schon im Bankkonto oder in einer anderen Datei des Imports steht; der Nutzer führt sie zusammen oder behält beide ([Dubletten](api/finanzen.md#dubletten)) | gesucht in `finanzen.kontoimport.vorschau.Dublettenabgleich`, Auswahl `finanzen.kontoimport.Dublettenauswahl` (`ZUSAMMENFUEHREN`, `BEIDE_BEHALTEN`), für alle einer Datei `Dateiauswahl` (dazu `AUSLASSEN`) | `dubletten` in der Vorschau (`DublettendateiAntwort`), `/api/finanzen/importe/{id}/vorschau/dateien/{dateiId}/dubletten` (`DubletteAntwort`) | `kontoimport_dateiauswahl`, `kontoimport_einzelauswahl` | „Mögliche Dubletten“, „Zusammenführen“, „Beide behalten“, „Einzeln gewählt“ |
| Treffer | Wie sicher eine Dublette ist: eindeutig, unsicher von Hand oder unsicher schon importiert | `finanzen.kontoimport.vorschau.Treffer` | `treffer` (`EINDEUTIG`, `UNSICHER_VON_HAND`, `UNSICHER_SCHON_IMPORTIERT`) | – (berechnet) | – |
| Gegenstück | Wozu eine gelesene Buchung eine Dublette ist: eine Buchung des Kontos oder eine Buchung einer anderen Datei des Imports | `Dublettenabgleich.Gegenstueck` | `gegenstueck` | – (berechnet) | – |
| Nicht gefundene Buchung | Buchung von Hand, die in den Auszügen fehlt, die ihren Tag abdecken; der Nutzer behält oder löscht sie beim Import (KS-11) | Auswahl `finanzen.kontoimport.NichtGefundenAuswahl` (`BEHALTEN`, `LOESCHEN`) | `nichtGefunden` in der Vorschau (`NichtGefundeneBuchungAntwort`) | `kontoimport_nicht_gefunden` | „Nicht im Auszug gefundene Buchungen“, „Behalten“, „Beim Import löschen“ |

## Geplante Module

Die Module haben noch keinen Code. Ihre Namen sind vorläufig und werden im ersten Issue des Moduls festgelegt;
bis dahin gibt es nur Modul, Komponente, API-Pfad und Route der SPA.

| Begriff | Bedeutung | Code | API | Tabelle | SPA |
|---|---|---|---|---|---|
| Versorgung | Komponente für Strom-, Gas- und Wasserverträge | `Komponente.VERSORGUNGSVERTRAEGE`, Modul `versorgung` | `VERSORGUNGSVERTRAEGE`, `/api/versorgung/**` | – | `/versorgung`, `features/versorgung` (geplant); „Versorgungsverträge“ überall in der Oberfläche, kurz „Versorgung“ in der Tab-Leiste |
| Versorgungsvertrag | Vertrag über Strom, Gas oder Wasser mit Abschlägen und Zählerständen; eigenständig, erscheint nicht unter den Verträgen | – | – | – | – |
| Abschlag | Regelmäßige Vorauszahlung auf einen Versorgungsvertrag | – | – | – | – |
| Zählerstand | Abgelesener Stand eines Zählers an einem Tag | – | – | – | – |
| Portfolio | Komponente für Depots mit ihren Positionen | `Komponente.PORTFOLIO`, Modul `portfolio` | `PORTFOLIO`, `/api/portfolio/**` | – | `/portfolio`, `features/portfolio` (geplant); „Portfolio“ überall in der Oberfläche |
| Depot | Sammlung von Wertpapieren bei einer Bank | – | – | – | – |
| Position | Bestand eines Wertpapiers in einem Depot | – | – | – | – |
| Kurs | Preis eines Wertpapiers an einem Tag; nicht der Wechselkurs | – | – | – | – |

## Bereich

„Bereich“ ist kein Fachbegriff, sondern das Wort der Oberfläche für ein Fachmodul, so wie der Nutzer es sieht:
ein Eintrag im Hauptmenü mit seinen Seiten.

- **Erlaubt** in Texten der Oberfläche und in Namen der SPA, die sich auf die Navigation beziehen (`bereichGuard`,
  `HAUPTMENUE_BEREICHE`, Typ `Bereich` im Hauptmenü).
- **Sonst** heißt es Fachmodul oder Komponente: Ein Ordner `features/<modul>` heißt wie das Fachmodul im Backend
  (`features/vertraege`, `features/finanzen`), und Doku und Code der SPA nennen ihn „Fachmodul“, nicht
  „Fachbereich“. Was gebucht wird, ist die Komponente. `features/start`, `features/einstellungen`,
  `features/anmeldung` und `features/rechtliches` sind keine Fachmodule.

„Komponente“ allein ist immer der Fachbegriff. Ein Bauteil von Angular heißt in der Doku „Angular-Komponente“; im
Code bleibt es bei `@Component` und den Endungen der SPA (`-seite`, `-dialog`).

## Nicht verwendete Wörter

| Nicht | Sondern | Anmerkung |
|---|---|---|
| Account, User | Konto, Nutzer | auch nicht in Namen von Methoden und Tests |
| Geldkonto | Bankkonto | früherer Arbeitstitel |
| Konto für ein Bankkonto im Code | Bankkonto | „Konto“ allein ist im Code das Nutzerkonto, als Wortteil in `finanzen` aber das Bankkonto (siehe [Finanzen](#finanzen)); in der Oberfläche heißt das Bankkonto „Konto“, wo der Zusammenhang klar ist |
| Import im Code | Kontoimport | `import` darf in Java kein Paketname sein; in der Oberfläche „Import“ |
| Auszug im Code | Kontoauszug | in der Oberfläche „Auszug“, wo der Zusammenhang klar ist |
| Bereich im Code | Fachmodul, Komponente | außer in Namen der SPA für die Navigation, siehe [Bereich](#bereich) |
| Fachbereich | Fachmodul | auch nicht in der Doku der SPA |
| Komponente für ein Bauteil von Angular | Angular-Komponente | siehe [Bereich](#bereich) |
| Tenant | Haushalt | nur im Zusammenhang mit Hibernate-`@TenantId` (`HaushaltTenantResolver`) |
| Buchungen als Modul | `finanzen` | „Buchung“ bleibt der Begriff für eine Ein- oder Ausgabe |
| Vertragsübersicht für die Kennzahlen | Übersicht der Verträge | siehe [Verträge](#verträge) |
