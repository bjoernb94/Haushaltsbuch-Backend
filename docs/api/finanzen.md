# Finanzen

Endpunkte des Moduls Finanzen für die SPA. Was für alle Endpunkte gilt (Anmeldung, Fehlerantworten, Feldregeln,
Datenformate, Methoden und `version`), steht in der [API](../api.md).

Komponente `FINANZUEBERSICHT`. Datumsangaben und Beträge im Format aus
[Geldbeträge und Datum](../api.md#geldbeträge-und-datum). Die Fachbegriffe und ihre Namen in Code, API und Datenbank
stehen im [Glossar](../glossar.md#finanzen). Die Anforderungen (KA-…, FÜ-…, HR-…, KS-…, KO-…, BE-…, BU-…, KB-…, IM-…, LE-…, PR-…, IL-…) stammen aus
der [Spec der Finanzübersicht](https://claude.ai/artifact/LfNRm15WWtE31wg5cuLRfj).

## Fehlercodes

Zusätzlich zu den [allgemeinen Codes](../api.md#fehlerantworten):

| `code`             | Status | Bedeutung                                                                                     |
|--------------------|--------|-----------------------------------------------------------------------------------------------|
| `NUR_FUER_INHABER` | 403    | eigenes Konto eines anderen Mitglieds, das für den Haushalt sichtbar ist: nur ansehen, auch seine Buchungen, siehe [Sichtbarkeit](#sichtbarkeit) |
| `AUS_KONTOAUSZUG`  | 409    | Buchung aus einem Kontoauszug: lässt sich nicht löschen, siehe [Buchung löschen](#buchung-löschen) |
| `IMPORT_OFFEN`     | 409    | das Konto hat schon einen offenen Import (LE-5), siehe [Import anlegen](#import-anlegen) |
| `BANK_NICHT_LESBAR` | 409   | Auszüge der Bank des Kontos lassen sich nicht lesen (IM-11), siehe [Import anlegen](#import-anlegen) |
| `IMPORT_NICHT_AENDERBAR` | 409 | der Import ist in einem Zustand, der das nicht erlaubt, siehe [Zustände](#zustände) |
| `IMPORT_OHNE_DATEIEN` | 409 | Lesen ohne hochgeladene Datei, siehe [Dateien lesen](#dateien-lesen) |
| `DATEI_LEER`       | 400    | hochgeladene Datei ohne Inhalt, siehe [Datei hochladen](#datei-hochladen) |
| `IMPORT_ZU_GROSS`  | 413    | alle Dateien eines Imports zusammen über 100&nbsp;MB, siehe [Datei hochladen](#datei-hochladen) |
| `DATEIEN_IM_HAUSHALT_ZU_GROSS` | 413 | alle Dateien der offenen Importe des Haushalts zusammen über 500&nbsp;MB, siehe [Datei hochladen](#datei-hochladen) |
| `VORSCHAU_VERALTET` | 409   | das Konto hat sich seit der Vorschau geändert, siehe [Import übernehmen](#import-übernehmen) |
| `KEINE_NEUEN_BUCHUNGEN` | 409 | der Import brächte weder eine neue Buchung noch vervollständigte Angaben, siehe [Import übernehmen](#import-übernehmen) |

Die Regeln in `felder` bei `VALIDIERUNG` stehen beim jeweiligen Endpunkt.

## Sichtbarkeit

Jedes Bankkonto hat einen **Inhaber** (`inhaberId`, die Keycloak-ID eines Mitglieds; `null` = gemeinsam) und eine
**Sichtbarkeit** (`sichtbarFuerHaushalt`). Ein Nutzer sieht eigene, gemeinsame und für den Haushalt freigegebene Konten.
Ein privates Konto eines anderen Mitglieds gibt es für ihn nicht: Es fehlt in jeder Liste, in der Auswahl der Banken
und im [Datenexport](../api.md#daten-exportieren), sein Abruf ergibt **404** `NICHT_GEFUNDEN` wie ein Konto eines
fremden Haushalts.

Ändern und löschen darf ein Nutzer eigene und gemeinsame Konten (HR-1, HR-2), ebenso deren Buchungen. Ein für den
Haushalt sichtbares eigenes Konto eines anderen Mitglieds sieht er nur an (HR-3): [Ändern](#bankkonto-ändern),
[Löschen](#bankkonto-löschen) und jede Änderung an seinen [Buchungen](#buchungen) ergeben **403** `NUR_FUER_INHABER`.
Die SPA leitet das nicht selbst aus `inhaberId` ab: Jedes Konto sagt mit `bearbeitbar`, ob der Nutzer es ändern darf,
und nennt dann mit `inhaberVorname` den Inhaber („Konto von Erika“); in der [Liste der Buchungen](#buchungen-auflisten)
sind dann alle Flags `false`. Den Vornamen liest das Backend bei jeder Anfrage aus Keycloak und speichert ihn nicht.
Antwortet Keycloak nicht rechtzeitig, liefern [Auflisten](#bankkonten-auflisten) und [Abrufen](#bankkonto-abrufen)
mit einem solchen Konto **503** `KEYCLOAK_NICHT_ERREICHBAR`.

Löscht ein Mitglied sein [Konto](../api.md#konto-löschen) und der Haushalt bleibt, sind alle Bankkonten, deren Inhaber
es war, gelöscht, private und sichtbare, mit Buchungen, Salden und Importen. Die anderen Mitglieder verlieren damit
auch die sichtbaren; gemeinsame Konten bleiben. Die IBAN eines solchen Kontos ist danach wieder frei (kein
`IbanVergeben`).

Vorerst besteht jeder Haushalt aus einer Person (HR-9): Ein neues Konto gehört immer dem, der es anlegt, und ist
privat. Die Anfrage nimmt Inhaber und Sichtbarkeit noch nicht an; das kommt mit mehreren Mitgliedern
([#15](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/15)).

## Banken

`GET /api/finanzen/banken` liefert die Auswahl für „Konto anlegen“ (KA-3): erst die bekannten Banken in fester
Reihenfolge, dann die anderen Banken aus den Konten, die der Nutzer sieht, alphabetisch.

```json
[
  { "schluessel": "ING", "name": "ING", "lesbareFormate": ["CSV", "PDF"] },
  { "schluessel": "DEUTSCHE_BANK", "name": "Deutsche Bank", "lesbareFormate": [] },
  { "schluessel": "FNZ", "name": "FNZ Bank", "lesbareFormate": [] },
  { "schluessel": null, "name": "Sparkasse Köln", "lesbareFormate": [] }
]
```

| Feld | Bedeutung |
|---|---|
| `schluessel` | bekannte Bank aus dem Bankkatalog der Bibliothek Kontoauszug-Import ([ADR 0044](../entscheidungen/0044-bankkonten-bank-und-sichtbarkeit.md)): `ING`, `DEUTSCHE_BANK`, `FNZ`. Ändert sich nie; neue Banken kommen mit neuen Versionen der Bibliothek dazu, die SPA nimmt die Liste deshalb wie geliefert. `null` = eine andere Bank |
| `name` | Anzeigename der bekannten Bank oder der eingegebene Name der anderen |
| `lesbareFormate` | Formate, deren Kontoauszüge sich importieren lassen: `CSV`, `PDF`, `CAMT_053` (XML). Leer heißt, Auszüge dieser Bank sind noch nicht lesbar; die SPA zeigt dann den Hinweis aus KA-3. Bei anderen Banken immer leer |

Andere Banken sind eine Gruppe je Name ohne Groß- und Kleinschreibung: Wer „SPARKASSE köln“ eingibt und es schon
„Sparkasse Köln“ gibt, bekommt diese Schreibweise.

## Bankkonto anlegen

`POST /api/finanzen/bankkonten` (CSRF-Token nötig) → **201** mit `Location` und dem [Bankkonto](#antwort):

```json
{
  "bankSchluessel": "ING",
  "bankName": null,
  "name": "Rücklagen",
  "kontotyp": "TAGESGELD",
  "waehrung": "EUR",
  "iban": "de41 5001 0517 0123 4567 89",
  "zinssatz": "2.25"
}
```

| Feld | Pflicht | Werte und Regeln |
|---|---|---|
| `bankSchluessel` | eins von beiden | `schluessel` einer bekannten [Bank](#banken), sonst Feldfehler `Unbekannt` |
| `bankName` | eins von beiden | Name einer anderen Bank, höchstens 100 Zeichen; die Schreibweise einer vorhandenen wird übernommen ([Banken](#banken)). Ist es der Name oder Schlüssel einer bekannten Bank (z.&nbsp;B. „ing“), Feldfehler `BankInAuswahl` mit `parameter.bank` (Anzeigename, z.&nbsp;B. `ING`): Die Bank steht in der Auswahl |
| `name` | ja | Kontoname, höchstens 100 Zeichen |
| `kontotyp` | ja | `GIROKONTO`, `TAGESGELD`, `FESTGELD`, `SPARKONTO` |
| `waehrung` | ja | Schema `Waehrung` (sonst Feldfehler `ErlaubteWaehrung`, `parameter.waehrungen`); die SPA belegt sie mit der Währung des Haushalts vor |
| `iban` | ja | Leerzeichen und Kleinbuchstaben erlaubt, gespeichert und ausgeliefert ohne Leerzeichen in Großbuchstaben. Gültig (Feldfehler `Iban`), wenn die Prüfsumme stimmt und eine deutsche IBAN 22 Zeichen hat (KA-4). Weitere Feldfehler siehe unten |
| `zinssatz` | nein | Prozent pro Jahr, nur zur Dokumentation (KA-11). Dezimal-String von 0 bis 100 mit höchstens zwei Nachkommastellen (Feldfehler `Dezimalzahl`, `DecimalMin`, `DecimalMax`, `Digits`); die Antwort liefert zwei (`"2.50"`) |

Leere Texte werden `null` (siehe [Texte](../api.md#texte)). Inhaber und Sichtbarkeit setzt das Backend
([Sichtbarkeit](#sichtbarkeit)).

**Regeln über mehrere Felder** und Prüfungen gegen Bankkatalog und Haushalt, alle als Feldfehler bei `VALIDIERUNG`:

| Regel | Feldfehler |
|---|---|
| genau eins von `bankSchluessel` und `bankName` | `GenauEineBank` an `bankSchluessel` |
| kein `zinssatz` beim `GIROKONTO` | `KeinZinssatzBeimGirokonto` an `zinssatz` |
| die IBAN gibt es im Haushalt noch nicht, auch nicht in einem privaten Konto eines anderen Mitglieds (KA-10); eine IBAN in einem anderen Haushalt stört nicht | `IbanVergeben` an `iban` |
| gehört eine deutsche IBAN laut Bankleitzahl zu einer bekannten Bank, ist das die gewählte (KA-12) | `IbanAndererBank` an `iban`, `parameter.bank` ist der Anzeigename der Bank, zu der sie gehört („Diese IBAN gehört zur ING. Bitte wähle oben die ING.“) |
| eine deutsche IBAN bei einer bekannten Bank gehört zu ihr (KA-12) | `IbanNichtVonBank` an `iban`, `parameter.bank` ist der Anzeigename der gewählten Bank („Diese IBAN gehört nicht zur ING.“) |

Ob Bank und IBAN zusammenpassen, prüft nur das Backend beim Speichern, damit die Bankleitzahlen nicht in der SPA
stehen. Für IBANs aus anderen Ländern kennt der Bankkatalog keine Bankleitzahlen; sie werden nur auf die Prüfsumme
geprüft, auch bei einer bekannten Bank. Ist die IBAN schon vergeben, entfällt die Prüfung der Bank. Legen zwei
gleichzeitig dieselbe IBAN an, antwortet das Backend dem zweiten mit **409** `KONFLIKT`, sonst gilt `IbanVergeben`
(**400**).

## Antwort

Ein Bankkonto (Schema `BankkontoAntwort`), so auch in [auflisten](#bankkonten-auflisten). Das einzelne Konto hat
weitere Felder, siehe [Bankkonto abrufen](#bankkonto-abrufen):

```json
{
  "id": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "version": 0,
  "bank": { "schluessel": "ING", "name": "ING", "lesbareFormate": ["CSV", "PDF"] },
  "name": "Rücklagen",
  "kontotyp": "TAGESGELD",
  "waehrung": "EUR",
  "iban": "DE41500105170123456789",
  "zinssatz": "2.25",
  "inhaberId": "0b7e5e8c-2a4f-4f39-9a51-6f0d2c7c1e2a",
  "inhaberVorname": null,
  "sichtbarFuerHaushalt": false,
  "bearbeitbar": true,
  "kontostand": null,
  "kontostandUmgerechnet": null,
  "stand": null,
  "buchungenVonHand": 0,
  "tageOhneNeuenAuszug": null,
  "offenerImport": { "id": "8c1d2e3f-4a5b-4c6d-9e7f-0a1b2c3d4e5f", "zustand": "LESEN" }
}
```

| Feld | Bedeutung |
|---|---|
| `bank` | die [Bank](#banken) wie in der Auswahl |
| `name`, `kontotyp`, `waehrung`, `zinssatz` | wie beim [Anlegen](#bankkonto-anlegen); die IBAN bereinigt |
| `inhaberId` | Keycloak-ID des Inhabers, `null` = gemeinsames Konto ([Sichtbarkeit](#sichtbarkeit)) |
| `inhaberVorname` | Vorname des Inhabers für „Konto von Erika“, nur wenn `bearbeitbar` `false` ist; sonst `null`, ebenso wenn der Inhaber keinen Vornamen hat oder nicht mehr in Keycloak steht |
| `sichtbarFuerHaushalt` | ob andere Mitglieder ein eigenes Konto sehen; gemeinsame sind immer `true` |
| `bearbeitbar` | ob der Nutzer das Konto und seine Buchungen ändern und löschen darf: eigene und gemeinsame Konten (HR-1, HR-2). `false` beim sichtbaren Konto eines anderen Mitglieds (HR-3); die SPA zeigt es nur zum Ansehen, ohne „Buchung erfassen“, „Importieren“ und „Konto bearbeiten“ |
| `kontostand` | Anfangsbestand plus alle Buchungen, siehe [Kontostand](#kontostand) (Schema `Betrag`, in der Währung des Kontos); `null` ohne Buchungen, dann zeigt die SPA „–“ und „Noch keine Buchungen“ (FÜ-8) |
| `kontostandUmgerechnet` | `kontostand` in der Haushaltswährung mit dem heutigen Kurs der EZB, gerundet (FÜ-6, „umgerechnet 1.328,50 €“; Schema `Betrag`). Nur, wenn die Währung des Kontos eine andere ist; sonst `null`, ebenso ohne Buchungen und ohne Kurs (EZB nicht erreichbar und nichts im Cache). Ein Konto mit `kontostand` in einer anderen Währung und `kontostandUmgerechnet` `null` fehlt also in den Summen (FÜ-13, [Kennzahlen](#kennzahlen)) |
| `stand` | Tag, bis zu dem der letzte Kontoauszug reicht (KS-9); `null` ohne Kontoauszug, die SPA zeigt dann „–“ (BE-6) |
| `buchungenVonHand` | Anzahl der Buchungen von Hand nach `stand` („+ 1 Buchung von Hand“); ohne Kontoauszug alle Buchungen von Hand |
| `tageOhneNeuenAuszug` | Tage von `stand` bis heute, wenn sie die Grenze des Kontotyps überschreiten (FÜ-7, gelb „Seit 104 Tagen kein neuer Auszug“): mehr als 35 bei `GIROKONTO`, mehr als 100 bei `TAGESGELD` und `SPARKONTO`, bei `FESTGELD` nie. Sonst `null`, auch ohne Kontoauszug |
| `offenerImport` | der [Kontoimport](#kontoimport), der noch nicht übernommen ist (höchstens einer, LE-5), mit seinem [Zustand](#zustände); `null` ohne. Damit führt „Importieren“ zum laufenden Import, statt einen neuen anzulegen |

## Bankkonten auflisten

`GET /api/finanzen/bankkonten` liefert die sichtbaren Konten nach Bank gruppiert (FÜ-1), ohne Konten eine leere
Liste. Die Banken stehen alphabetisch nach `name` (ohne Groß- und Kleinschreibung und Akzente), darin die Konten nach
`name`:

```json
[
  { "bank": { "schluessel": "DEUTSCHE_BANK", "name": "Deutsche Bank", "lesbareFormate": [] },
    "zwischensumme": null,
    "bankkonten": [ { "id": "…", "name": "Gehalt", "…": "…" } ] },
  { "bank": { "schluessel": "ING", "name": "ING", "lesbareFormate": ["CSV", "PDF"] },
    "zwischensumme": { "wert": "4857.12", "waehrung": "EUR" },
    "bankkonten": [ { "id": "…", "name": "Haushaltskonto", "…": "…" }, { "id": "…", "name": "Rücklagen", "…": "…" } ] }
]
```

Jedes Konto wie in der [Antwort](#antwort). `zwischensumme` ist die Summe der Kontostände der Bank in der
Haushaltswährung, gerechnet wie der Gesamtsaldo der [Kennzahlen](#kennzahlen), erst ab zwei Konten mit Buchungen
(FÜ-4); sonst `null`. Fehlt ein Kurs, fehlt das Konto darin wie dort. Keycloak nicht erreichbar, während ein Konto eines anderen Mitglieds den
Vornamen braucht: **503** `KEYCLOAK_NICHT_ERREICHBAR` ([Sichtbarkeit](#sichtbarkeit)).

## Bankkonto abrufen

`GET /api/finanzen/bankkonten/{id}` → das Konto für Kontoseite und „Konto bearbeiten“ (Schema
`BankkontoDetailsAntwort`): alle Felder der [Antwort](#antwort) und dazu

```json
{
  "id": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "…": "…",
  "buchungenVonHand": 1,
  "waehrungAenderbar": false,
  "ibanAenderbar": true,
  "anzahlBuchungen": 1,
  "buchungsstand": 1,
  "ersterBuchungstag": "2026-12-18",
  "abgedeckteZeitraeume": [],
  "eingegebenerKontostand": { "datum": "2026-12-17", "betrag": "1250.00" },
  "kontostandLautAuszug": null,
  "abweichungVomAuszug": null
}
```

| Feld | Bedeutung |
|---|---|
| `waehrungAenderbar` | `false`, sobald das Konto Buchungen oder einen offenen Import hat (KB-4); die SPA sperrt dann das Feld |
| `ibanAenderbar` | `false`, solange es einen Import gibt, auch einen offenen (KB-8). Sind alle Importe gelöscht, wieder `true` |
| `anzahlBuchungen` | Anzahl der Buchungen für die Rückfrage beim [Löschen](#bankkonto-löschen) (KB-6), ohne Anfangsbestand und Ausgleich |
| `buchungsstand` | steigt mit jeder Änderung an Buchungen, am eingegebenen Kontostand und an Importen, nicht aber `version`: Eine neue Buchung gibt beim Bearbeiten des Kontos keinen Konflikt. Daran erkennt die [Übernahme eines Imports](#import-übernehmen) eine veraltete Vorschau |
| `ersterBuchungstag` | frühester Tag einer neuen Buchung: der Tag nach dem Anfangsbestand, alles davor steckt schon in ihm (Feldfehler `VorErstemBuchungstag`, BE). `null`, solange es keinen bekannten Kontostand gibt, also vor der ersten Buchung |
| `abgedeckteZeitraeume` | Tage mit Kontoauszug als `von`/`bis` (beide eingeschlossen), aus den übernommenen Importen, sortiert, aneinandergrenzende zusammengefasst; liegt das Datum einer neuen Buchung darin, zeigt die SPA den Hinweis aus BE-5. Ohne Import leer |
| `eingegebenerKontostand` | der Kontostand, den der Nutzer eingegeben hat, vor der ersten Buchung (BE-6) oder beim Import (KS-3, KS-13), mit seinem Tag: Feld „Kontostand am …“ in „Konto bearbeiten“ (KB-7). Nur, wenn er der neueste Saldo ist; `null` ohne oder, wenn ein Kontoauszug neuer ist, dann fehlt das Feld |
| `kontostandLautAuszug` | „Kontostand laut letztem Auszug“ mit `datum` und `betrag`: Kontostand am Ende von `stand`, ohne Buchungen von Hand, die in keinem Auszug stehen, wie in der [Vorschau](#import-vorschau). `null` ohne Kontoauszug oder, wenn sich nichts berechnen lässt (KS-8) |
| `abweichungVomAuszug` | für den Info-Knopf am Kontostand (KS-9): die Buchungen von Hand, um die `kontostand` von `kontostandLautAuszug` abweicht, als Summen mit Vorzeichen in der Währung des Kontos. `nichtImAuszug`: Buchungen von Hand bis einschließlich `stand`, die also in keinem Auszug stehen („Dazu kommen −39,90 € aus Buchungen, die noch in keinem Auszug stehen“), auch an Tagen ohne Auszug; `vonHandNachStand`: die nach `stand` („Dazu kommt 1 Buchung von Hand mit −42,00 €“, die Anzahl ist `buchungenVonHand`). Jede Summe `null` ohne solche Buchungen. Zusammen mit `kontostandLautAuszug.betrag` ergeben sie `kontostand`. `null` ohne `kontostandLautAuszug` oder ohne Buchungen von Hand; die SPA zeigt dann keinen Info-Knopf |

Die Liste hat diese Felder nicht, damit sie nicht je Konto zählen muss.

Unbekannte ID, Konto eines anderen Haushalts oder privates Konto eines anderen Mitglieds: **404** `NICHT_GEFUNDEN`.
Keycloak nicht erreichbar beim Konto eines anderen Mitglieds: **503** `KEYCLOAK_NICHT_ERREICHBAR`.

## Kennzahlen

`GET /api/finanzen/uebersicht` → **200** mit den Kennzahlen über alle Konten, die der Nutzer sehen darf
([Sichtbarkeit](#sichtbarkeit)), für den Kopf der Finanzübersicht (FÜ-3) und die Kachel auf der Startseite (ST-1,
ST-2), zum heutigen Tag berechnet. Private Konten anderer Mitglieder zählen nie mit:

```json
{
  "gesamtsaldo": { "wert": "18437.12", "waehrung": "EUR" },
  "girokonten": { "wert": "3328.62", "waehrung": "EUR" },
  "erspartes": { "wert": "15108.50", "waehrung": "EUR" },
  "veraenderung": { "wert": "412.30", "waehrung": "EUR" },
  "veraenderungMonat": "2026-12",
  "ausgelasseneKonten": [ { "id": "…", "name": "Notgroschen", "grund": "ALTER_AUSZUG" } ],
  "aeltesterStand": { "id": "…", "name": "Notgroschen", "stand": "2026-09-10" },
  "kontenOhneBuchungen": false,
  "umgerechnet": true,
  "unvollstaendig": false,
  "kursVom": "2026-12-22",
  "startseite": [
    { "id": "…", "name": "Notgroschen", "bank": { "schluessel": "ING", "name": "ING", "lesbareFormate": ["CSV", "PDF"] },
      "kontotyp": "TAGESGELD", "kontostand": { "wert": "5000.00", "waehrung": "EUR" },
      "kontostandUmgerechnet": null, "stand": "2026-09-10", "tageOhneNeuenAuszug": 109 }
  ]
}
```

- **Summen** in der Haushaltswährung: jedes Konto mit seinem `kontostand`, in einer anderen Währung mit dem heutigen
  Kurs der EZB umgerechnet, ungerundet; gerundet wird erst die Summe
  ([ADR 0033](../entscheidungen/0033-summen-in-der-haushaltswaehrung.md)). Konten ohne Buchungen zählen nicht (FÜ-8).
  - `gesamtsaldo`: alle Konten; `null`, wenn kein Konto Buchungen hat, die SPA zeigt dann „–“.
  - `girokonten`: die Konten vom Typ `GIROKONTO`; `erspartes`: `TAGESGELD`, `FESTGELD` und `SPARKONTO`. Beide `null`
    wie `gesamtsaldo`, sonst ohne passendes Konto `0`.
- **Veränderung im Monat** (`veraenderung`, „Veränderung 12/2026“): Einnahmen minus Ausgaben im laufenden
  Kalendermonat `veraenderungMonat` bis heute, also die Summe von `einnahmen` minus `ausgaben` des laufenden Monats in
  der [Liste der Buchungen](#buchungen-auflisten) der einbezogenen Konten, mit dem
  heutigen Kurs. Umbuchungen zwischen einbezogenen Konten heben sich auf. Nicht einbezogen sind Konten ohne Buchungen,
  Festgeld und Konten mit Hinweis auf einen alten Auszug (`tageOhneNeuenAuszug`, FÜ-7), denn bei ihnen fehlt der
  Monat sicher; Konten nur mit Buchungen von Hand zählen mit. `veraenderungMonat` ist `null` ohne ein Konto mit
  Buchungen, `veraenderung` außerdem, wenn kein Konto mitzählt; die SPA zeigt dann „–“.
- **`ausgelasseneKonten`:** die Konten mit Buchungen, die nicht in `veraenderung` zählen, für den Info-Text, nach
  Name. Ein Konto, das nur wegen eines fehlenden Kurses fehlt, steht nicht darin, das sagt `unvollstaendig`. Je Konto
  nennt `grund` den ersten zutreffenden in dieser Reihenfolge, damit der Info-Text sagt, warum es fehlt:
  - `FESTGELD`: Festgeld zählt nie mit.
  - `ALTER_AUSZUG`: Hinweis auf einen alten Auszug (`tageOhneNeuenAuszug`, FÜ-7).
- **`aeltesterStand`:** das Konto mit dem ältesten `stand` für den Satz „Die Konten haben unterschiedliche Stände, der
  älteste ist vom …“; nur, wenn die Konten mit Buchungen und Kontoauszug verschiedene Stände haben, sonst `null`.
  Konten ohne Kontoauszug zählen dafür nicht.
- **`kontenOhneBuchungen`:** `true`, wenn ein Konto keine Buchungen hat („Konten ohne Buchungen zählen noch nicht
  mit.“).
- **`umgerechnet`**, **`unvollstaendig`**, **`kursVom`:** wie bei der
  [Übersicht der Verträge](vertraege.md#übersicht-der-verträge), für alle Summen dieser Antwort zusammen. Fehlt ein
  Kurs, fehlt das Konto in jeder Summe, die übrigen zählen (FÜ-13).
- **`startseite`:** höchstens sechs Konten für die Kachel (ST-2), nur mit den Angaben, die sie zeigt; die Felder wie in
  der [Antwort](#antwort). Zuerst die Konten mit Hinweis auf einen alten Auszug, die mit den meisten Tagen zuerst;
  dann die im Minus, die niedrigsten zuerst; dann die übrigen mit Buchungen, die höchsten zuerst; zuletzt die ohne
  Buchungen. Verglichen wird in der Haushaltswährung, ein Konto ohne Kurs steht am Ende seiner Gruppe, bei Gleichstand
  nach Name.
- Ohne Konten: alle Beträge und `veraenderungMonat`, `aeltesterStand` und `kursVom` `null`, die Listen leer, die
  Kennzeichen `false`.

## Bankkonto ändern

`PUT /api/finanzen/bankkonten/{id}` (CSRF-Token nötig) ersetzt alle Angaben (KB-1) → **200** mit dem Konto wie beim
[Abrufen](#bankkonto-abrufen). Die Anfrage (Schema `BankkontoAenderung`) hat alle Felder wie beim
[Anlegen](#bankkonto-anlegen) mit denselben Regeln und dazu `version` (Pflicht, siehe
[Fachendpunkte](../api.md#fachendpunkte)):

```json
{
  "version": 0,
  "bankSchluessel": "ING",
  "bankName": null,
  "name": "Rücklagen",
  "kontotyp": "TAGESGELD",
  "waehrung": "EUR",
  "iban": "DE41500105170123456789",
  "zinssatz": "2.25",
  "kontostand": "1250.00"
}
```

`kontostand` korrigiert den [eingegebenen Kontostand](#bankkonto-abrufen) (KB-7): Pflicht, wenn es ihn gibt
(`eingegebenerKontostand` ist nicht `null`), sonst `null`. Dezimal-String, darf negativ sein (`Dezimalzahl`, `Digits`).
Der Tag bleibt, der Anfangsbestand und damit der Kontostand werden neu berechnet; `buchungsstand` steigt, `version`
nur, wenn sich auch andere Angaben ändern.

Die eigene IBAN ist nicht `IbanVergeben`. Inhaber und Sichtbarkeit bleiben, wie sie sind
([Sichtbarkeit](#sichtbarkeit)). Zusätzlich zu den Regeln beim Anlegen:

| Regel | Feldfehler |
|---|---|
| eine gesperrte Angabe (`waehrungAenderbar` bzw. `ibanAenderbar` ist `false`) bleibt, wie sie ist; die IBAN zählt in bereinigter Form | `NichtAenderbar` an `waehrung` bzw. `iban`; dann entfallen die übrigen Prüfungen der IBAN |
| `kontostand` nur mit eingegebenem Kontostand | `NichtAenderbar` an `kontostand` |
| `kontostand` mit eingegebenem Kontostand | `NotNull` an `kontostand` |
| `kontostand` mit höchstens so vielen Nachkommastellen wie die `waehrung` | `Nachkommastellen` an `kontostand`, `parameter.stellen` |

Veraltete `version`: **409** `KONFLIKT`, ebenso eine gleichzeitig vergebene IBAN wie beim
[Anlegen](#bankkonto-anlegen). Sichtbares eigenes Konto eines anderen Mitglieds: **403** `NUR_FUER_INHABER`. Sonst
nicht sichtbar: **404** `NICHT_GEFUNDEN`.

## Bankkonto löschen

`DELETE /api/finanzen/bankkonten/{id}?version=<version>` (CSRF-Token nötig) → **204**. Löscht das Konto endgültig
mit allen Buchungen, Kontoauszügen und Importen, auch einem offenen (KB-6). Die Rückfrage der SPA nennt
`anzahlBuchungen` aus dem [Abrufen](#bankkonto-abrufen).

Veraltete `version`: **409** `KONFLIKT`, das Konto bleibt. **403** und **404** wie beim [Ändern](#bankkonto-ändern),
auch für ein schon gelöschtes Konto.

## Kontostand

Der Kontostand wird immer berechnet, niemand trägt ihn direkt ein (KS-1, ADR
[0045](../entscheidungen/0045-kontostand-aus-bekanntem-kontostand.md)). Gespeichert sind nur die Buchungen und die
**Salden** des Kontos ([ADR 0052](../entscheidungen/0052-salden-in-einer-tabelle.md)): Beträge am Ende eines Tags,
Anfangs- und Endsaldo der übernommenen Kontoauszüge oder vom Nutzer eingegeben. Der neueste ist der **bekannte
Kontostand**. Daraus folgt beim Lesen:

- **Anfangsbestand** (KS-1, KS-3): bekannter Kontostand minus alle Buchungen bis zu seinem Tag, die in einem
  Kontoauszug stehen. Buchungen von Hand zählen dabei nicht, sonst hätten sie keine Wirkung (KS-10). Er steht am Tag
  vor der ersten Buchung, höchstens am Tag des bekannten Kontostands, und zählt weder als Einnahme noch als Ausgabe
  (KS-7).
- **Kontostand:** Anfangsbestand plus alle Buchungen, von Hand erfasste sofort, auch ohne Kontoauszug (KS-10).
- **Erster Buchungstag:** der Tag nach dem Anfangsbestand. Vorher lässt sich nichts buchen, alles davor steckt schon
  im Anfangsbestand.

Beispiel ohne Kontoauszug: Die erste Buchung am 18.12.2026 über −42,00&nbsp;€ fragt nach dem Kontostand davor
(`kontostandDavor`, BE-6), z.&nbsp;B. 1.250,00&nbsp;€. Er wird zum bekannten Kontostand am 17.12.2026, der Anfangsbestand
ist 1.250,00&nbsp;€ am 17.12., der Kontostand 1.208,00&nbsp;€. Dieser Tag bleibt, auch wenn die Buchung später auf einen
anderen Tag gelegt wird; korrigieren lässt sich nur der Betrag ([Bankkonto ändern](#bankkonto-ändern), KB-7). Wird
die letzte Buchung eines Kontos ohne Kontoauszug gelöscht, entfällt auch der eingegebene Kontostand, und die nächste
Buchung fragt neu.

Mit Kontoauszügen (gespeichert mit der [Übernahme](#import-übernehmen), berechnet
schon in der [Import-Vorschau](#import-vorschau)), Beispiel der Spec: Ist der bekannte Kontostand 1.528,62&nbsp;€ am
18.12.2026 und enthalten die Auszüge im Dezember +528,62&nbsp;€, ist der Anfangsbestand 1.000,00&nbsp;€ am 30.11. Kommt
der November mit +350,00&nbsp;€ dazu, sind es 650,00&nbsp;€ am 31.10.; der Kontostand bleibt (KS-4).

Salden kommen aus den Auszügen (Anfangs- und Endsaldo), vom Nutzer in der Vorschau (Kontostand-Frage und -Vergleich,
gespeichert als Endsaldo der neuesten Datei) und vor der ersten Buchung (BE-6). Ein Saldo aus einem Auszug am
selben Tag oder später ersetzt einen eingegebenen (KS-12); ein eingegebener, der neuer ist als jeder Auszug, bleibt
(KS-13). Der ersetzte bleibt gespeichert und zählt wieder, wenn der [Import gelöscht](#import-löschen) wird
([ADR 0053](../entscheidungen/0053-import-als-ganzes-loeschen.md)). Der Anfangsbestand wird vom neuesten Saldo zurückgerechnet, Ausgleiche eingeschlossen.

- **Ausgleich** (KS-5, KS-13, KS-16): Die Auszüge werden nach Beginn durchgegangen; jeder Saldo wird mit dem Stand
  an seinem Tag verglichen, dem Saldo davor plus den Buchungen aus Auszügen dazwischen. Den Unterschied gleicht ein
  Ausgleich aus, am letzten Tag eines fehlenden Zeitraums dazwischen. Ohne einen steht er bei einem eingegebenen Saldo
  am Tag vor der Datei, sonst am letzten Tag ohne Auszug, ohne solche Tage am Tag des Saldos: Dann passt eine Datei
  nicht zu ihren Buchungen. Beispiel der Spec: Der Januar 2023 endet mit 1.840,00&nbsp;€, der März beginnt mit
  1.527,60&nbsp;€, also ein Ausgleich über −312,40&nbsp;€ am 28.02.2023. Überschneiden sich Auszüge, zählt jede
  Buchung einmal, und der Anfangssaldo des späteren wird mit dem Stand an seinem Vortag verglichen; Ausgleiche, die
  dabei schon gesetzt sind, zählen mit. So gibt es für einen Unterschied genau einen Ausgleich.
- **Fehlender Zeitraum** (KS-14): zwischen zwei Auszügen. Nennen beide den Saldo an der Lücke, fehlen deren Tage,
  wenn die Salden abweichen; Tage ohne Buchung zwischen zwei CSV mit Saldo fehlen also nicht. Fehlt ein Saldo (meist
  CSV), lässt sich nichts berechnen (KS-8), und es fehlen die ganzen leeren Monate dazwischen, z.&nbsp;B. „Daten vom
  01.10.2026 bis 30.11.2026 fehlen“.

## Buchungen

Unter `/api/finanzen/bankkonten/{id}/buchungen` eines Kontos, das der Nutzer sieht; ändern darf er sie wie das Konto
selbst ([Sichtbarkeit](#sichtbarkeit), HK-2), lesen jeder, der das Konto sieht. Jede Änderung erhöht den
`buchungsstand` des Kontos, nicht seine `version`; eine, die nur die Kategorie ändert, erhöht ihn nicht
([Buchung ändern](#buchung-ändern)). Konto unbekannt, in einem anderen Haushalt oder privat eines anderen Mitglieds, ebenso eine Buchung eines anderen Kontos:
**404** `NICHT_GEFUNDEN`.

Was sich an einer Buchung ändern lässt (BU-1 bis BU-6):

| `herkunft` | Name | Kategorie | Richtung, Betrag, Datum, Verwendungszweck | Löschen |
|---|---|---|---|---|
| `VON_HAND` | ja | ja | ja | ja |
| `IMPORT` (aus einem Kontoauszug) | ja | ja | nein | nein |

Anfangsbestand und Ausgleich sind berechnet und keine Buchungen, die sich ansprechen lassen; sie stehen nur in der
[Liste](#buchungen-auflisten).

### Buchungen auflisten

`GET /api/finanzen/bankkonten/{id}/buchungen` liefert die Buchungen eines Kalendermonats (KO-2, KO-12) oder die
Treffer einer Suche, nach Monaten, mit Anfangsbestand und Ausgleichen, auf Wunsch nach Kategorie gefiltert (Schema
`BuchungslisteAntwort`):

```json
{
  "waehrung": "EUR",
  "monate": [
    {
      "monat": "2026-12",
      "summe": "-62.00",
      "einnahmen": "0.00",
      "ausgaben": "62.00",
      "buchungen": [
        {
          "id": "6c3e2a51-0f0e-4d6b-9b6e-1d2c3b4a5f60",
          "version": 0,
          "herkunft": "VON_HAND",
          "kennzeichen": "VON_HAND_ERFASST",
          "richtung": "AUSGABE",
          "betrag": "42.00",
          "betragMitVorzeichen": "-42.00",
          "datum": "2026-12-18",
          "name": "Konzertkarten",
          "nameLautBank": null,
          "verwendungszweck": null,
          "buchungstext": null,
          "mandat": null,
          "referenz": null,
          "gegenIban": null,
          "kategorie": { "id": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b", "schluessel": "FREIZEIT", "name": null, "farbe": "PFLAUME" },
          "kategorieHerkunft": "VON_HAND",
          "nameAenderbar": true,
          "angabenAenderbar": true,
          "loeschbar": true,
          "berechnung": null
        }
      ]
    }
  ],
  "ersterMonat": "2020-03",
  "letzterMonat": "2026-12",
  "laufenderMonat": "2026-12",
  "monateMitBuchungen": ["2026-12", "2026-11", "2026-09", "2020-03"],
  "weitereTreffer": false,
  "anzahlOhneKategorie": 7,
  "kategorienImKonto": ["2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b"]
}
```

| Feld | Bedeutung |
|---|---|
| `waehrung` | Währung des Kontos, gilt für alle Beträge der Liste |
| `monate` | ohne Suche genau ein Eintrag, der Monat, der kommt (siehe Monate), auch ohne Buchungen oder Treffer des [Filters](#filter-nach-kategorie); mit Suche oder `alleMonate` alle Monate mit Treffern, neueste zuerst. Ohne jeden Eintrag im Konto leer |
| `monate[].monat` | `JJJJ-MM` |
| `monate[].summe` | Summe der Ein- und Ausgaben des Monats mit Vorzeichen; `null` bei weniger als zwei. Anfangsbestand und Ausgleich zählen nicht mit, weder in der Summe noch beim Zählen (KS-7). Mit Filter nur die gelieferten Treffer |
| `monate[].einnahmen`, `monate[].ausgaben` | für die Kennzahlen der Kontoseite (KO-8, „Ausgaben 12/2026“): Summe der Buchungen des Monats über 0 (`einnahmen`) und unter 0 (`ausgaben`, als positiver Betrag, wie „Ausgaben“ ihn zeigt), ohne solche je `0` („0,00 €“, KO-9), nie `null`. Es zählen alle gespeicherten Buchungen, aus Auszügen und von Hand, auch Umbuchungen; Anfangsbestand und Ausgleich nicht. Ob die Auszüge den Monat ganz enthalten, spielt keine Rolle: Was nach `stand` noch nicht importiert oder von Hand gebucht ist, fehlt, im laufenden Monat also alles nach heute. Bei einer Suche und mit `alleMonate` nur die gelieferten Treffer, wie `summe`; mit Filter im Monat dagegen alle Buchungen des Monats, wie ohne Filter |
| `monate[].buchungen` | neueste zuerst, bei gleichem Tag die zuletzt angelegte; Anfangsbestand und Ausgleich nach den gespeicherten ihres Tages |
| `ersterMonat` | ältester Monat mit einem Eintrag, Anfangsbestand und Ausgleich eingeschlossen; `null` ohne Eintrag |
| `letzterMonat` | der laufende Monat oder, liegt die neueste Buchung später (Import mit Datum nach heute), deren Monat; `null` ohne Eintrag |
| `laufenderMonat` | der Monat von heute, wie „heute“ bei den Verträgen, auch ohne Eintrag: für „Zum aktuellen Monat“, die SPA kennt „heute“ nicht ([ADR 0010](../entscheidungen/0010-berechnungen-nur-im-backend.md)) |
| `monateMitBuchungen` | alle Monate mit mindestens einem Eintrag (auch nur Anfangsbestand oder Ausgleich), neueste zuerst, für die Punkte in der Monatswahl; unabhängig von einer Suche. Mit Filter nur die Monate mit gespeicherten Buchungen, die zum Filter passen (ohne die Suche): Monate mit nur Anfangsbestand oder Ausgleich fehlen dann |
| `weitereTreffer` | `true`, wenn eine Suche oder `alleMonate` mehr als 200 Treffer hat und nur die neuesten 200 kommen (siehe Suche); sonst immer `false` |
| `anzahlOhneKategorie` | wie viele gespeicherte Buchungen des Kontos offen sind (ohne Kategorie), im ganzen Konto, unabhängig von Monat, Filter und Suche: für „Im ganzen Konto sind es 7.“ (AN-15). Anfangsbestand und Ausgleich zählen nicht |
| `kategorienImKonto` | die IDs aller Kategorien, die Buchungen dieses Kontos haben, auch ausgeblendete, unabhängig von Monat, Filter und Suche, sortiert: Daraus kennt der Filter die ausgeblendeten, die im Konto noch vorkommen. `nutzung.buchungen` im [Katalog](kategorien.md#kategorien-abrufen) zählt über alle Konten und taugt dafür nicht |

Je Buchung die Felder der [Buchung](#buchung) ohne `bankkontoId`, dazu:

| Feld | Bedeutung |
|---|---|
| `id`, `version` | `null` bei Anfangsbestand und Ausgleich |
| `herkunft` | `VON_HAND`, `IMPORT`, `ANFANGSBESTAND` oder `AUSGLEICH` |
| `kennzeichen` | Label an der Buchung (KO-4): `VON_HAND_ERFASST` (von Hand, an einem Tag ohne Kontoauszug, z.&nbsp;B. nach dem letzten), `NOCH_NICHT_IM_AUSZUG` (von Hand, an einem Tag, den ein Auszug abdeckt, ohne darin zu stehen), `AUTOMATISCH_BERECHNET` (Anfangsbestand und Ausgleich); `null` bei `IMPORT` |
| `richtung` | `null` bei Anfangsbestand und Ausgleich: Sie sind keine Ein- oder Ausgabe, die SPA zeigt den Betrag ohne deren Farbe |
| `name` | `null` bei Anfangsbestand und Ausgleich; den Namen setzt die SPA („Anfangsbestand“, „Ausgleich Februar 2023“) |
| `kategorie`, `kategorieHerkunft` | `null` bei Anfangsbestand und Ausgleich: Sie haben nie eine Kategorie (AN-10) |
| `nameAenderbar`, `angabenAenderbar`, `loeschbar` | was sich ändern lässt (Tabelle oben, BU-6): `angabenAenderbar` sind Richtung, Betrag, Datum und Verwendungszweck. Die Kategorie lässt sich ändern, wenn `nameAenderbar` ist. Alle `false`, wenn das Konto nicht `bearbeitbar` ist ([Sichtbarkeit](#sichtbarkeit)) |
| `berechnung` | nur bei Anfangsbestand und Ausgleich: die Werte für den Info-Knopf, siehe [Berechnete Buchungen](#berechnete-buchungen); sonst `null` |

**Monate** ([ADR 0056](../entscheidungen/0056-buchungen-monatsweise-abrufen.md)): Ohne Suche kommt genau ein
Kalendermonat mit allen seinen Buchungen: ohne Parameter der laufende, mit `?monat=2024-08` dieser, auch wenn er keine
Buchung hat (dann `buchungen: []`, `einnahmen` und `ausgaben` `0`, `summe` `null`). Wählbar ist jeder Monat von
`ersterMonat` bis `letzterMonat`; liegt `monat` davor oder danach, kommt die nächstliegende Grenze, und `monate[0].monat`
nennt, welcher es ist. Ohne jeden Eintrag im Konto ist `monate` leer, die Grenzen sind `null`.

**Suche** (KO-5) mit den Parametern `suche`, `betrag` und `datum`; eine Buchung ist ein Treffer, wenn eine davon
passt. Die SPA übersetzt die Eingabe des Nutzers in diese Formen, das Backend wertet das Format des Nutzers nicht aus
([ADR 0036](../entscheidungen/0036-sprache-und-format-am-nutzer.md)); aus „42“ macht sie z.&nbsp;B.
`?suche=42&betrag=42`, aus „18.12.2026“ `?suche=18.12.2026&datum=2026-12-18`.

| Parameter | Treffer |
|---|---|
| `suche` | der Text irgendwo in `name`, `nameLautBank` oder `verwendungszweck` (BU-5), Groß- und Kleinschreibung egal |
| `betrag` | Anfang des Betrags ohne Vorzeichen, geschrieben mit Punkt und zwei Nachkommastellen (`420.00`): `42` findet 42,00, 42,50, 420,00 und 4.250,00, `42.` und `42.5` nur Beträge mit 42 vor dem Komma. Form: Ziffern, danach höchstens ein Punkt mit bis zu zwei Ziffern; kein Vorzeichen, kein Tausenderpunkt |
| `datum` | Anfang des Datums `JJJJ-MM-TT`: `2026` das Jahr, `2026-12` den Monat, `2026-1` Oktober bis Dezember, `2026-12-18` den Tag. Form: das Jahr, danach Teile von Monat und Tag |

Anfangsbestand und Ausgleich haben keinen Text und werden nur über `betrag` und `datum` gefunden. Bei einer Suche
kommen die Treffer auf einmal, höchstens die neuesten 200 gespeicherten Buchungen, `monat` gilt nicht, und die Summen
beziehen sich nur auf die gelieferten Treffer. Gibt es mehr, ist `weitereTreffer` `true`; der älteste gelieferte Monat
kann dann unvollständig sein, und der Anfangsbestand fehlt, weil er vor allen Buchungen liegt. Der Anfangsbestand zählt
nicht zu den 200. Geblättert wird in Treffern nicht, die SPA bittet um eine genauere Suche. Leere Parameter
zählen nicht; ohne jeden kommt ein Monat. Ein Wert in anderer Form, auch `monat`: **400** `ANFRAGE_UNGUELTIG`.

#### Filter nach Kategorie

Der Parameter `kategorie` (AN-15) nimmt die ID einer Kategorie oder `OHNE` für die offenen Buchungen, die ohne
Kategorie; einen Zustand „bewusst ohne Kategorie“ gibt es nicht. Anfangsbestand und Ausgleich haben nie eine Kategorie
und kommen im Filter nie vor.

- **Ohne Suche** grenzt er den gewählten Monat ein; `monat` gilt weiter, der Filter ändert den Zeitraum nie. Ein Monat
  ohne Treffer kommt mit `buchungen: []`, nicht als Fehler. `buchungen` und `summe` zeigen nur Treffer, `einnahmen` und
  `ausgaben` bleiben die des ganzen Monats, `ersterMonat` und `letzterMonat` wie ohne Filter.
- **Mit Suche** müssen Kategorie und Suche zutreffen; es gilt alles zur Suche: alle Monate, höchstens 200 Treffer,
  Summen der Treffer.
- **`alleMonate=true`**, nur mit `kategorie=OHNE` und ohne Suche: die offenen Buchungen aller Monate, nach Monaten,
  höchstens die neuesten 200, mit `weitereTreffer` wie bei der Suche; `monat` gilt nicht. Für „Alle zuordnen“.
- Auch nach einer ausgeblendeten Kategorie lässt sich filtern. Eine unbekannte, gelöschte oder fremde ID findet
  nichts, ohne Fehler: Die SPA hält den Filter in der Adresse, ein altes Lesezeichen kann eine gelöschte nennen.

`kategorie` in anderer Form (auch `ohne` klein), `alleMonate` mit einer Kategorie-ID, ohne `kategorie` oder mit
`suche`, `betrag` oder `datum`: **400** `ANFRAGE_UNGUELTIG`.

### Berechnete Buchungen

`berechnung` an Anfangsbestand und Ausgleich (Schema `BerechneteBuchungAntwort`) liefert die Werte für den Info-Knopf am
Label „automatisch berechnet“ (BU-6), keine fertigen Texte; Datum und Betrag stehen an der Buchung selbst.

```json
{
  "grund": "FEHLENDE_AUSZUEGE",
  "fehltVon": "2026-11-01",
  "fehltBis": "2026-11-30",
  "saldoDavor": "770.00",
  "saldoDanach": "650.00",
  "datei": null
}
```

| `grund` | bei | gesetzte Felder |
|---|---|---|
| `EINGEGEBENER_KONTOSTAND` | Anfangsbestand: aus dem Kontostand, den der Nutzer eingegeben hat (KS-3); „berechnet aus 1.528,62 € minus 528,62 € Buchungen“ | `saldoDanach` (der eingegebene Kontostand; in der Vorschau `null`, solange er offen ist) |
| `EINGEGEBENER_KONTOSTAND` | Ausgleich: Unterschied zum eingegebenen Kontostand (KS-13) | `fehltVon`, `fehltBis`, wenn ein Zeitraum fehlt |
| `AELTESTER_AUSZUG` | Anfangsbestand: aus dem Anfangssaldo des ältesten Auszugs (KS-2) | `datei` |
| `FEHLENDE_AUSZUEGE` | Ausgleich: Lücke zwischen zwei Auszügen (KS-5) | `fehltVon`, `fehltBis`, `saldoDavor` (Stand vor der Lücke, meist der Endsaldo davor), `saldoDanach` (Anfangssaldo danach) |
| `UNVOLLSTAENDIGER_AUSZUG` | Ausgleich: Der Endsaldo einer Datei passt nicht zu ihren Buchungen (KS-16), oder der Anfangssaldo eines Auszugs nicht zum Stand an seinem Vortag, ohne dass Tage fehlen; die SPA warnt, dass nicht alle Buchungen gelesen wurden | `datei` (die Datei, deren Endsaldo abweicht, sonst die davor) |

Nicht gesetzte Felder sind `null`; Beträge in der Währung des Kontos. Im Konto stehen nach der
[Übernahme](#import-übernehmen) dieselben wie in der [Import-Vorschau](#import-vorschau).

### Buchung

Antwort beim Erfassen und Ändern (Schema `BuchungAntwort`):

```json
{
  "id": "6c3e2a51-0f0e-4d6b-9b6e-1d2c3b4a5f60",
  "version": 0,
  "bankkontoId": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "herkunft": "VON_HAND",
  "richtung": "AUSGABE",
  "betrag": "42.00",
  "betragMitVorzeichen": "-42.00",
  "datum": "2026-12-18",
  "name": "Konzertkarten",
  "nameLautBank": null,
  "verwendungszweck": null,
  "buchungstext": null,
  "mandat": null,
  "referenz": null,
  "gegenIban": null,
  "kategorie": null,
  "kategorieHerkunft": null
}
```

| Feld | Bedeutung |
|---|---|
| `herkunft` | `VON_HAND` oder `IMPORT` (aus einem Kontoauszug); `ANFANGSBESTAND` und `AUSGLEICH` kommen nur in der [Liste](#buchungen-auflisten) vor |
| `richtung` | `AUSGABE` oder `EINNAHME` |
| `betrag` | ohne Vorzeichen, in der Währung des Kontos mit ihren Nachkommastellen |
| `betragMitVorzeichen` | wie er im Kontostand zählt: Ausgaben negativ |
| `name` | der Name, den die SPA zeigt: bei `IMPORT` der eigene, sonst der laut Bank; `null`, wenn der Auszug keinen nennt (z.&nbsp;B. bei Zinsen) und der Nutzer keinen gesetzt hat |
| `nameLautBank` | nur bei `IMPORT`: der Name aus dem Kontoauszug, bleibt gespeichert und steht im Dialog (BU-5); sonst `null` |
| `verwendungszweck` | freiwillig, `null` ohne |
| `kategorie` | die Kategorie aus dem [Katalog](kategorien.md) als `{ id, schluessel, name, farbe }` (wie bei den [Verträgen](vertraege.md#kategorien)), auch eine inzwischen ausgeblendete; `null`, solange die Buchung offen ist (AN-10, AN-21) |
| `kategorieHerkunft` | wer die Kategorie gesetzt hat: `VON_HAND` (der Nutzer) oder `REGEL`; eine von Hand gewinnt gegen jede Regel. `null` genau dann, wenn `kategorie` `null` ist: Einen Zustand „bewusst ohne Kategorie“ gibt es nicht. Gespeichert statt berechnet ([ADR 0058](../entscheidungen/0058-kategoriezuordnung-an-der-buchung-speichern.md)) |
| `buchungstext`, `mandat`, `referenz`, `gegenIban` | nur bei `IMPORT`, jede wenn der Auszug sie nennt, sonst `null`: die Art der Buchung laut Bank (z.&nbsp;B. „Lastschrift“, „Gehalt/Rente“), die Mandatsreferenz einer SEPA-Lastschrift, die Referenz der Buchung (z.&nbsp;B. die Ende-zu-Ende-Referenz) und die IBAN der Gegenseite ohne Leerzeichen in Großbuchstaben. Nicht änderbar (BU-4); die Suche (KO-5) und die [Dubletten](#dubletten) beachten sie nicht. Welche Bank was nennt, steht in der [Bibliothek](https://github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import); die ING nennt keine IBAN der Gegenseite, das Mandat nur im Kontoauszug als PDF |

### Buchung erfassen

`POST /api/finanzen/bankkonten/{id}/buchungen` (CSRF-Token nötig) → **201** mit der [Buchung](#buchung), ohne
`Location` (es gibt keinen Abruf einer einzelnen Buchung):

```json
{
  "richtung": "AUSGABE",
  "betrag": "42.00",
  "datum": "2026-12-18",
  "name": "Konzertkarten",
  "verwendungszweck": null,
  "kategorieId": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b",
  "kontostandDavor": "1250.00"
}
```

| Feld | Pflicht | Werte und Regeln |
|---|---|---|
| `richtung` | ja | `AUSGABE` oder `EINNAHME`; bestimmt allein das Vorzeichen (BE-4) |
| `betrag` | ja | Dezimal-String größer 0 ohne Vorzeichen mit höchstens 2 Nachkommastellen (`Dezimalzahl`, `OhneVorzeichen`, `Positive`, `Digits`). Bei `"-42"` kommen `OhneVorzeichen` und `Positive`, die SPA zeigt den Text von `OhneVorzeichen` („Bitte ohne Vorzeichen eingeben.“); `"+42"` ist keine `Dezimalzahl` |
| `datum` | ja | Schema `Datum` (`Datum`, `PlausiblesDatum`); die SPA belegt heute vor, die Grenzen prüft das Backend (siehe unten) |
| `name` | ja | höchstens 200 Zeichen |
| `verwendungszweck` | nein | höchstens 500 Zeichen |
| `kategorieId` | nein | Kategorie aus dem Katalog des Haushalts mit `fuerBuchungen`, nicht ausgeblendet, jeder `art`, unabhängig von der `richtung` (eine Erstattung steht in einer Ausgabenkategorie). Mit ihr ist die Kategorie von Hand gesetzt, ohne ist die Buchung offen |
| `kontostandDavor` | siehe unten | Kontostand vor dieser Buchung (BE-6), Dezimal-String, darf negativ sein (`Dezimalzahl`, `Digits`) |

Leere Texte werden `null` (siehe [Texte](../api.md#texte)). Prüfungen gegen Konto und heute, alle als Feldfehler bei
`VALIDIERUNG`:

| Regel | Feldfehler |
|---|---|
| `datum` nicht nach heute (Europe/Berlin) | `DatumInZukunft` an `datum` |
| `datum` nicht vor `ersterBuchungstag` des Kontos ([Bankkonto abrufen](#bankkonto-abrufen)): Alles davor steckt schon im Anfangsbestand | `VorErstemBuchungstag` an `datum`, `parameter.ab` ist der erste erlaubte Tag („Bitte wähle ein Datum ab dem 01.11.2022.“) |
| ohne bekannten Kontostand (erste Buchung, `ersterBuchungstag` ist `null`) ist `kontostandDavor` Pflicht; er wird zum bekannten Kontostand am Tag vor `datum` ([Kontostand](#kontostand)) | `NotNull` an `kontostandDavor` |
| mit bekanntem Kontostand gibt es kein `kontostandDavor`; korrigiert wird er unter [Bankkonto ändern](#bankkonto-ändern) | `NichtAenderbar` an `kontostandDavor` |
| `betrag` und `kontostandDavor` mit höchstens so vielen Nachkommastellen wie die Währung des Kontos (2, bei `ISK` 0) | `Nachkommastellen`, `parameter.stellen` |
| `kategorieId` ist eine Kategorie des Haushalts für Buchungen, nicht ausgeblendet; beim Ändern darf die gespeicherte ausgeblendet sein | `Unbekannt` an `kategorieId` („Diese Kategorie gibt es nicht mehr. Bitte wähle eine andere.“) |

Ob das Datum in einem Zeitraum mit Kontoauszug liegt (Hinweis aus BE-5), prüft die SPA mit `abgedeckteZeitraeume`;
speichern geht trotzdem. Sichtbares eigenes Konto eines anderen Mitglieds: **403** `NUR_FUER_INHABER`.

### Buchung ändern

`PUT /api/finanzen/bankkonten/{id}/buchungen/{buchungId}` (CSRF-Token nötig) → **200** mit der [Buchung](#buchung).
Die Anfrage (Schema `BuchungAenderung`) hat die Felder wie beim [Erfassen](#buchung-erfassen) ohne
`kontostandDavor`, dazu `version` (Pflicht):

```json
{
  "version": 0,
  "richtung": "AUSGABE",
  "betrag": "42.00",
  "datum": "2026-12-18",
  "name": "Konzertkarten",
  "verwendungszweck": null,
  "kategorieId": null
}
```

- **`VON_HAND`** (BU-2): Alle Angaben ändern sich, mit denselben Regeln wie beim Erfassen; `name` ist Pflicht
  (`NotNull` an `name`). Der Kontostand wird neu berechnet.
- **`IMPORT`** (BU-4): Nur der Name ändert sich. Die SPA schickt die übrigen Angaben wie geliefert; weicht eine ab,
  Feldfehler `NichtAenderbar` an `richtung`, `betrag`, `datum` bzw. `verwendungszweck`. Ein leerer `name` stellt den
  Namen der Bank wieder her (`name` ist dann wieder `nameLautBank`).
- **Kategorie** bei beiden (AN-11): Die SPA schickt `kategorieId` immer mit, wie geliefert, wenn der Nutzer sie nicht
  ändert. Nur eine andere Kategorie als die gespeicherte ist danach von Hand gesetzt (`kategorieHerkunft`
  `VON_HAND`); dieselbe lässt auch die Herkunft, wie sie ist. Wer nur den Namen ändert, macht aus einer Zuordnung durch
  eine Regel also keine von Hand. `null` macht die Buchung offen; eine Regel darf sie dann wieder zuordnen. Regeln
  gegen `kategorieId` wie beim [Erfassen](#buchung-erfassen); die gespeicherte Kategorie bleibt erlaubt, auch wenn sie
  inzwischen ausgeblendet ist (AN-19).
- Ändert sich nur die Kategorie, steigt die `version` der Buchung, der `buchungsstand` des Kontos nicht: Die
  [Vorschau](#import-vorschau) eines offenen Imports bleibt gültig, der Import kennt keine Kategorien.

Veraltete `version`: **409** `KONFLIKT`. **403** und **404** wie beim [Erfassen](#buchung-erfassen).

### Buchungen gemeinsam zuordnen

`PUT /api/finanzen/bankkonten/{id}/buchungen/kategorien` (CSRF-Token nötig) ordnet mehrere Buchungen des Kontos in
einem Schritt einer Kategorie zu oder macht sie offen (AN-16):

```json
{
  "buchungIds": ["6c3e2a51-0f0e-4d6b-9b6e-1d2c3b4a5f60", "0b7e4c2d-9a1f-4e3b-8c5d-2f6a7b8c9d0e"],
  "kategorieId": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b"
}
```

→ **200**:

```json
{ "zuordnungId": "9d8c7b6a-5f4e-4d3c-2b1a-0f9e8d7c6b5a", "anzahl": 2 }
```

| Feld | Pflicht | Bedeutung |
|---|---|---|
| `buchungIds` | ja | 1 bis 500 gespeicherte Buchungen des Kontos, jeder `herkunft`; doppelte zählen einmal. Anfangsbestand und Ausgleich haben keine ID und lassen sich nicht wählen |
| `kategorieId` | nein | Kategorie wie beim [Erfassen](#buchung-erfassen): für Buchungen, nicht ausgeblendet, jeder `art`. `null` macht alle offen |
| `zuordnungId` | – | für [Zurücknehmen](#gemeinsames-zuordnen-zurücknehmen), z.&nbsp;B. mit „Rückgängig“ im Toast |
| `anzahl` | – | wie viele Buchungen zugeordnet sind, ohne doppelte |

- Mit einer Kategorie ist sie an jeder Buchung **von Hand** gesetzt (`kategorieHerkunft` `VON_HAND`), auch wenn eine
  Regel dieselbe schon zugeordnet hatte; `null` macht die Buchungen offen, ohne Herkunft. Anders als beim
  [Ändern](#buchung-ändern) einer einzelnen Buchung zählt also auch dieselbe Kategorie als von Hand.
- **Alles oder nichts**, ohne `version` je Buchung: Die letzte Zuordnung gilt. Die `version` jeder geänderten Buchung
  steigt, der `buchungsstand` des Kontos nicht.
- Das Backend merkt sich je Buchung Kategorie und Herkunft von davor, nur für die letzte Zuordnung des Kontos: Jede
  neue ersetzt die vorige ([ADR 0059](../entscheidungen/0059-gemeinsames-zuordnen-rueckgaengig-im-backend.md)).
- Danach lädt die SPA die [Liste](#buchungen-auflisten) neu, für die Buchungen und `anzahlOhneKategorie`.

| Regel | Fehler |
|---|---|
| `buchungIds` mit 1 bis 500 Einträgen | `Size` an `buchungIds` |
| `kategorieId` ist eine Kategorie des Haushalts für Buchungen, nicht ausgeblendet | `Unbekannt` an `kategorieId` („Diese Kategorie gibt es nicht mehr. Bitte wähle eine andere.“) |

Eine der Buchungen unbekannt oder in einem anderen Konto: **404** `NICHT_GEFUNDEN`, keine Buchung ändert sich. **403**
und **404** für das Konto wie beim [Erfassen](#buchung-erfassen).

### Gemeinsames Zuordnen zurücknehmen

`POST /api/finanzen/bankkonten/{id}/buchungen/kategorien/{zuordnungId}/zuruecknehmen` (CSRF-Token nötig, ohne Body)
stellt Kategorie und Herkunft jeder Buchung so wieder her, wie sie vor dem [gemeinsamen
Zuordnen](#buchungen-gemeinsam-zuordnen) waren, auch offen und durch eine Regel zugeordnet → **204**. Den alten Stand
kennt nur das Backend, die SPA schickt nur die `zuordnungId`.

- Eine Buchung, die inzwischen eine andere Kategorie hat als die der Zuordnung, bleibt, wie sie ist; ebenso eine,
  deren alte Kategorie es nicht mehr gibt. Eine inzwischen ausgeblendete kommt zurück. Eine gelöschte Buchung fehlt.
- Danach ist die Zuordnung verbraucht. „Zuordnung zurücksetzen“ mit den Regeln
  ([#421](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/421)) ist etwas anderes.

Zuordnung unbekannt, verbraucht oder durch eine neuere im Konto ersetzt: **404** `NICHT_GEFUNDEN`. **403** und **404**
für das Konto wie beim [Erfassen](#buchung-erfassen).

### Buchung löschen

`DELETE /api/finanzen/bankkonten/{id}/buchungen/{buchungId}?version=<version>` (CSRF-Token nötig) → **204**. Nur
Buchungen von Hand (BU-3); eine aus einem Kontoauszug ergibt **409** `AUS_KONTOAUSZUG`. War es die letzte Buchung
eines Kontos ohne Kontoauszug, entfällt auch der eingegebene Kontostand: `kontostand`, `ersterBuchungstag` und
`eingegebenerKontostand` sind danach `null`, und die nächste Buchung fragt wieder nach `kontostandDavor`.

Die Rückfrage („Dein Kontostand ändert sich dadurch von −124,80&nbsp;€ auf −82,80&nbsp;€.“) holt die SPA vorher mit
`GET /api/finanzen/bankkonten/{id}/buchungen/{buchungId}/loeschvorschau`, das nichts ändert:

```json
{
  "kontostandVorher": { "wert": "-124.80", "waehrung": "EUR" },
  "kontostandNachher": { "wert": "-82.80", "waehrung": "EUR" }
}
```

`kontostandNachher` ist `null`, wenn es die letzte Buchung ist: Danach hat das Konto keinen Kontostand mehr.

Veraltete `version`: **409** `KONFLIKT`, die Buchung bleibt. **403**, **404** und **409** `AUS_KONTOAUSZUG` gelten
für beide Endpunkte.

## Kontoimport

Kontoauszüge eines Bankkontos hochladen, im Hintergrund lesen und die [Vorschau](#import-vorschau) prüfen
(„Kontoauszüge importieren“ und „Import prüfen“) und [übernehmen](#import-übernehmen); übernommene Importe
[auflisten](#importe-auflisten) und als Ganzes [löschen](#import-löschen). Einen Import darf anlegen, ändern und
löschen, wer das Konto bearbeiten darf ([Sichtbarkeit](#sichtbarkeit)); beim sichtbaren Konto eines anderen Mitglieds **403**
`NUR_FUER_INHABER`, auch beim Abrufen. Unbekannte ID, Import oder Konto eines anderen Haushalts, privates Konto eines
anderen Mitglieds: **404** `NICHT_GEFUNDEN`.

Ein Import ohne `version`: Er gehört dem Nutzer, der ihn bearbeitet, und seine Endpunkte ändern ihn nur in den
erlaubten [Zuständen](#zustände). Unbestätigte Importe (alle außer `UEBERNOMMEN`) löscht das Backend 7 Tage nach der
letzten Änderung, mit ihren Dateien; Abrufen zählt nicht als Änderung.

### Zustände

| `zustand` | Bedeutung | Erlaubt |
|---|---|---|
| `HOCHLADEN` | Dateien sammeln; auch nach „Zurück“ und nach einer Datei eines anderen Kontos | Datei hochladen und entfernen, lesen, verwerfen |
| `LESEN` | das Backend liest die Dateien, eine nach der anderen; die SPA fragt den Fortschritt alle 2 Sekunden ab ([ADR 0048](../entscheidungen/0048-fortschritt-des-kontoimports-abfragen.md)) | verwerfen; lesen ändert nichts |
| `PRUEFEN` | alle Dateien gelesen, die [Vorschau](#import-vorschau) ist bereit | Vorschau abrufen, Entscheidungen speichern, übernehmen, Datei hochladen und entfernen (zurück zu `HOCHLADEN`), verwerfen |
| `FEHLGESCHLAGEN` | das Lesen ist dreimal an etwas außerhalb der Dateien gescheitert; „Erneut versuchen“ | Datei hochladen und entfernen (zurück zu `HOCHLADEN`), lesen, verwerfen |
| `UEBERNOMMEN` | die Buchungen und Salden stehen im Konto, Dateien und gelesene Buchungen sind gelöscht | [löschen](#import-löschen) |

Was nicht erlaubt ist: **409** `IMPORT_NICHT_AENDERBAR`. Wer eine Datei hinzufügt oder entfernt, nachdem gelesen
wurde, muss wieder [lesen](#dateien-lesen); gelesene Dateien behalten ihr Ergebnis, nur neue werden gelesen. Von den
[Entscheidungen](#entscheidungen-speichern) geht dabei die Antwort zum Kontostand verloren; die Auswahl bei Dubletten
und nicht gefundenen Buchungen bleibt für die Dateien und Buchungen, die es noch gibt.

### Import anlegen

`POST /api/finanzen/bankkonten/{bankkontoId}/importe` (CSRF-Token nötig, ohne Body) → **201** mit dem Import wie beim
[Abrufen](#import-abrufen) und `Location: /api/finanzen/importe/{id}`, Zustand `HOCHLADEN`.

- **409** `IMPORT_OFFEN`: Das Konto hat schon einen Import, der nicht übernommen ist (LE-5); die SPA öffnet den aus
  `offenerImport` am Konto.
- **409** `BANK_NICHT_LESBAR`: Die Bank hat keine `lesbareFormate`, auch jede andere Bank (IM-11).

### Import abrufen

`GET /api/finanzen/importe/{id}` → **200** (Schema `KontoimportAntwort`):

```json
{
  "id": "8c1d2e3f-4a5b-4c6d-9e7f-0a1b2c3d4e5f",
  "bankkontoId": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "zustand": "LESEN",
  "dateienGelesen": 1,
  "dateienGesamt": 2,
  "dateien": [
    { "id": "1f6b…", "name": "Umsatzanzeige_2026-11.csv", "groesse": 1461, "format": "CSV", "ergebnis": "GELESEN" },
    { "id": "7a2c…", "name": "Kontoauszug_2026-10.pdf", "groesse": 84211, "format": null, "ergebnis": null }
  ]
}
```

| Feld | Bedeutung |
|---|---|
| `dateienGelesen`, `dateienGesamt` | Fortschritt „1 von 2 Dateien gelesen“; gelesen heißt: mit `ergebnis`, auch ausgelassen |
| `dateien` | in der Reihenfolge des Hochladens |
| `name` | Dateiname, wie hochgeladen, ohne Pfad und Steuerzeichen, höchstens 255 Zeichen |
| `groesse` | in Byte |
| `format` | `PDF`, `CSV` oder `CAMT_053` (XML), sobald ein Leser die Datei erkannt hat; sonst `null` |
| `ergebnis` | `null`, solange die Datei nicht gelesen ist, sonst siehe unten |

| `ergebnis` | Bedeutung | SPA |
|---|---|---|
| `GELESEN` | gelesen, die Buchungen kommen in die Vorschau | – |
| `NICHT_LESBAR` | kaputt oder unplausibel (z.&nbsp;B. ein Datum vor 1900, ein Betrag mit zu vielen Nachkommastellen, ein Text länger als in einer [Buchung](#buchung): Name 200, Verwendungszweck 500, Buchungstext und Mandat 100, Referenz 200, IBAN der Gegenseite 34 Zeichen) | ausgelassen |
| `ZU_UMFANGREICH` | zu groß zum Lesen: Sie übersteigt eine Grenze beim Lesen (etwa die Seitenzahl), oder das Backend brach zweimal beim Lesen ab | ausgelassen, mit dem Hinweis, die Datei aufzuteilen oder einen kürzeren Zeitraum zu exportieren |
| `PASSWORT` | PDF mit Passwort | ausgelassen |
| `UNBEKANNTES_FORMAT` | kein Kontoauszug der Bank des Kontos | ausgelassen |
| `ANDERE_WAEHRUNG` | Auszug in einer anderen Währung als das Konto (IM-9) | ausgelassen |
| `ANDERES_KONTO` | die IBAN im Auszug ist nicht die des Kontos (LE-4); der Import geht zurück zu `HOCHLADEN`, wenn alle gelesen sind | Datei entfernen |

Ausgelassene Dateien halten den Import nicht auf; nur `ANDERES_KONTO` hält ihn in `HOCHLADEN`, bis die Datei entfernt
ist.

### Datei hochladen

`POST /api/finanzen/importe/{id}/dateien` (CSRF-Token nötig) als `multipart/form-data` mit einer Datei im Teil
`datei` → **201** mit der Datei wie in `dateien`. Der Dateiname bestimmt nicht das Format; das erkennt erst das Lesen.

- **400** `DATEI_LEER`: Datei ohne Inhalt. **400** `ANFRAGE_UNGUELTIG`: Teil `datei` fehlt oder hat keinen Namen.
- **413** `DATEI_ZU_GROSS`: über 10&nbsp;MB (IM-10).
- **413** `IMPORT_ZU_GROSS`: alle Dateien des Imports zusammen über 100&nbsp;MB.
- **413** `DATEIEN_IM_HAUSHALT_ZU_GROSS`: alle Dateien der Importe des Haushalts, die nicht `UEBERNOMMEN` sind,
  zusammen über 500&nbsp;MB, dieser Import eingeschlossen. Übernommene zählen nicht, ihr Inhalt ist gelöscht. Sind
  beide Summen zu groß, kommt `IMPORT_ZU_GROSS`.
- **409** `IMPORT_NICHT_AENDERBAR`: in `LESEN` oder `UEBERNOMMEN`.

### Datei entfernen

`DELETE /api/finanzen/importe/{id}/dateien/{dateiId}` (CSRF-Token nötig) → **204**. **409** `IMPORT_NICHT_AENDERBAR`
wie beim Hochladen.

### Dateien lesen

`POST /api/finanzen/importe/{id}/lesen` (CSRF-Token nötig, ohne Body) → **200** mit dem Import, Zustand `LESEN`. Das
Backend liest danach im Hintergrund; die SPA [ruft ab](#import-abrufen), bis der Zustand nicht mehr `LESEN` ist. Auch
nach einem Neustart des Backends geht es mit den ungelesenen Dateien weiter.

- **409** `IMPORT_OHNE_DATEIEN`: Noch keine Datei hochgeladen.
- **409** `IMPORT_NICHT_AENDERBAR`: in `PRUEFEN` (erst eine Datei ändern) oder `UEBERNOMMEN`.

### Import-Vorschau

`GET /api/finanzen/importe/{id}/vorschau` → **200** (Schema `KontoimportVorschauAntwort`): was der Import am Konto
ändern würde („Import prüfen“). Geändert wird nichts. Das Backend rechnet bei jedem Abruf neu, mit dem Konto, wie es
gerade ist, und den gespeicherten [Entscheidungen](#entscheidungen-speichern); die SPA rechnet nichts selbst. Nur in
`PRUEFEN`, sonst **409** `IMPORT_NICHT_AENDERBAR`. Wie Anfangsbestand, Ausgleich und fehlende Zeiträume entstehen:
[Kontostand](#kontostand).

```json
{
  "id": "8c1d2e3f-4a5b-4c6d-9e7f-0a1b2c3d4e5f",
  "bankkontoId": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "buchungsstand": 0,
  "neueBuchungen": 3,
  "schonVorhanden": 0,
  "vervollstaendigteBuchungen": 0,
  "von": "2026-12-01",
  "bis": "2026-12-18",
  "kontostandDanach": "1528.62",
  "stand": "2026-12-18",
  "kontostandLautAuszug": "1528.62",
  "abweichungVomAuszug": null,
  "kontostandBleibt": false,
  "dateienGelesen": 1,
  "dateienGesamt": 2,
  "kontostand": {
    "art": "FRAGE", "datum": "2026-12-18", "berechnet": null, "fehltVon": null, "fehltBis": null,
    "antwortPflicht": true, "antwort": null, "betrag": "1528.62", "beantwortet": true
  },
  "ausgelassen": [
    { "id": "7a2c…", "name": "Kontoauszug_2026-11.pdf", "grund": "PASSWORT", "fehltVon": null, "fehltBis": null }
  ],
  "dubletten": [],
  "nichtGefunden": [],
  "ergaenzt": [
    {
      "herkunft": "ANFANGSBESTAND", "datum": "2026-11-30", "betrag": "1000.00",
      "berechnung": { "grund": "EINGEGEBENER_KONTOSTAND", "fehltVon": null, "fehltBis": null, "saldoDavor": null,
                      "saldoDanach": "1528.62", "datei": null },
      "bisherDatum": null, "bisherBetrag": null
    }
  ],
  "jahre": [
    { "jahr": 2026, "dateien": 1, "buchungen": 3,
      "eintraege": [ { "id": "1f6b…", "name": "Umsatzanzeige.csv", "buchungen": 3, "ergebnis": "GELESEN" } ] },
    { "jahr": null, "dateien": 0, "buchungen": 0,
      "eintraege": [ { "id": "7a2c…", "name": "Kontoauszug_2026-11.pdf", "buchungen": 0, "ergebnis": "PASSWORT" } ] }
  ]
}
```

| Feld | Bedeutung |
|---|---|
| `buchungsstand` | der [Buchungsstand](#bankkonto-abrufen) des Kontos, mit dem gerechnet wurde; die Übernahme schickt ihn mit und erkennt daran eine veraltete Vorschau (PR-12, [Übernahme](#import-übernehmen)) |
| `neueBuchungen` | gelesene Buchungen, die neu ins Konto kämen, ohne Anfangsbestand und Ausgleich; für den Hauptknopf „1.210 Buchungen importieren“ (PR-6) |
| `schonVorhanden` | „Schon vorhanden“: gelesene [Dubletten](#dubletten), die auf „Zusammenführen“ stehen, und alle Buchungen ausgelassener Dateien aus lauter Dubletten. `neueBuchungen` plus `schonVorhanden` sind alle gelesenen Buchungen |
| `vervollstaendigteBuchungen` | Buchungen aus einem Auszug, die schon im Konto stehen und an denen der Import mindestens eine leere [Angabe der Bank](#buchung) füllt, siehe [Dubletten](#dubletten); z.&nbsp;B. „48 Buchungen ergänzen“, wenn ein alter Auszug noch einmal kommt. Ergänzungen an Buchungen, die erst dieser Import bringt, zählen nicht |
| `von`, `bis` | erster und letzter Tag der gelesenen Dateien, auch solcher aus lauter Dubletten; die SPA zeigt die Monate („11/2022 – 12/2026“). `null` ohne gelesene Buchung |
| `kontostandDanach` | Kontostand nach dem Import; `null`, solange die Kontostand-Frage offen ist („Noch offen“), oder ohne Buchungen |
| `stand` | der [Stand](#bankkonto-abrufen) nach dem Import: der letzte Tag, den ein Auszug abdeckt, ein alter oder einer dieses Imports (KS-9); `null` ohne Auszug |
| `kontostandLautAuszug` | Kontostand am Ende von `stand`, wie ihn die Auszüge ergeben: ohne Buchungen von Hand, die in keinem Auszug stehen. Weicht er von `kontostandDanach` ab, erklärt der Info-Knopf den Unterschied (PR-10): die behaltenen [nicht gefundenen Buchungen](#nicht-gefundene-buchungen) und die Buchungen von Hand nach `stand` („+ 1 Buchung von Hand“). `null` wie `kontostandDanach` und ohne `stand` |
| `abweichungVomAuszug` | für den Info-Knopf an „Kontostand danach“ (PR-10), wenn `kontostandDanach` von `kontostandLautAuszug` abweicht, sonst `null`. `betrag`: `kontostandDanach` minus `kontostandLautAuszug`, mit Vorzeichen („Dazu kommen −39,90 € aus Buchungen von Hand, die nicht im Auszug stehen“). Den Unterschied machen die behaltenen [nicht gefundenen Buchungen](#nicht-gefundene-buchungen), die die SPA mit Namen nennt, und `weitereVonHand` weitere Buchungen von Hand ohne Auszug: nach `stand`, an Tagen, die kein Auszug abdeckt, oder mit einer Dublette auf „Beide behalten“ („und 1 weitere Buchung von Hand“) |
| `kontostandBleibt` | „Dein heutiger Kontostand bleibt gleich, die Dateien reichen weiter zurück“ am Info-Knopf: Das Konto hatte schon einen Kontostand, `kontostandDanach` ist derselbe, und `bis` liegt vor dem bisherigen [Stand](#bankkonto-abrufen) |
| `dateienGelesen`, `dateienGesamt` | „48 von 50 Dateien“; gelesen heißt hier: nicht ausgelassen |
| `kontostand` | die [Frage nach dem Kontostand](#frage-nach-dem-kontostand); `null`, wenn es keine gibt |
| `ausgelassen` | Dateien, die nicht gelesen wurden (PR-2), in der Reihenfolge des Hochladens; `grund` wie `ergebnis` beim [Abrufen](#import-abrufen). `fehltVon`, `fehltBis`: der Zeitraum, der deshalb fehlt. Den gibt es nur, wenn genau eine Datei ausgelassen ist und genau ein Zeitraum neu fehlt; sonst lässt sich nicht erkennen, welcher zu welcher Datei gehört |
| `dubletten` | „Mögliche Dubletten“: je Datei mit Dubletten, in der Reihenfolge des Hochladens, siehe [Dubletten](#dubletten) |
| `nichtGefunden` | „Nicht im Auszug gefundene Buchungen“, siehe [Nicht gefundene Buchungen](#nicht-gefundene-buchungen) |
| `ergaenzt` | „Automatisch ergänzt“: der Anfangsbestand, wenn er neu ist oder sich ändert, danach jeder neue Ausgleich. `herkunft` ist `ANFANGSBESTAND` oder `AUSGLEICH`, `berechnung` wie bei [Berechnete Buchungen](#berechnete-buchungen). `betrag` ist `null`, solange die Kontostand-Frage offen ist. `bisherDatum`, `bisherBetrag`: der bisherige Anfangsbestand („bisher 1.000,00 € am 30.11.2026“, KS-4, KS-12), sonst `null`. Ein Ausgleich mit `UNVOLLSTAENDIGER_AUSZUG` ist die Warnung, dass nicht alle Buchungen einer Datei gelesen wurden (KS-16) |
| `jahre` | „Gelesene Dateien“, neuestes Jahr zuerst. Je Jahr `dateien` (ohne ausgelassene), `buchungen` und die `eintraege` in der Reihenfolge des Hochladens. Eine gelesene Datei zählt im Jahr ihres letzten Tags, eine ausgelassene im Jahr ihres fehlenden Zeitraums; ohne Tag stehen sie zuletzt unter `"jahr": null` |

#### Frage nach dem Kontostand

`kontostand` (Schema `KontostandfrageAntwort`):

| Feld | Bedeutung |
|---|---|
| `art` | `FRAGE`: Keine Datei hat einen Saldo, und es ist keiner bekannt (KS-3). `VERGLEICH`: Ein Saldo ist bekannt, aus einem Auszug oder eingegeben, und die neueste Datei hat keinen und endet danach (KS-13). Ohne neue Buchungen gibt es keine Frage |
| `datum` | Tag der letzten gelesenen Buchung: „Kontostand am 18.12.2026“ |
| `berechnet` | nur beim Vergleich: der Kontostand an `datum` laut Auszügen, ohne Buchungen von Hand, die in keinem Auszug stehen („Waren am 18.12.2026 1.528,62 € auf dem Konto?“) |
| `fehltVon`, `fehltBis` | nur beim Vergleich: ein Zeitraum, der nach dem bekannten Saldo fehlt (KS-14), sonst `null` |
| `antwortPflicht` | bei der Frage immer; beim Vergleich nur mit fehlendem Zeitraum, dann ist nichts vorausgewählt. Sonst ist „Ja“ voreingestellt |
| `antwort`, `betrag` | die gespeicherten [Entscheidungen](#entscheidungen-speichern) |
| `beantwortet` | ob mit einer Antwort gerechnet wird: bei der Frage mit `betrag`, beim Vergleich mit `JA` oder mit `NEIN` und `betrag`. Die Voreinstellung „Ja“ allein zählt nicht als bestätigter Kontostand |

Mit einer Antwort wird der Betrag zum eingegebenen Endsaldo der neuesten Datei: bei `JA` der berechnete, sonst der
eingegebene. Weicht er vom berechneten ab, steht die Differenz als Ausgleich unter `ergaenzt`; ohne fehlenden Zeitraum
am Tag vor der ersten Buchung der Datei. Eine ausgelassene Datei aus lauter Dubletten zählt dabei nicht.

#### Dubletten

Eine Dublette ist eine gelesene Buchung, die wohl schon im Konto steht oder auch in einer anderen Datei des Imports
(Spec „Dubletten“, PR-3, PR-4, PR-11; [ADR 0051](../entscheidungen/0051-dubletten-beim-kontoimport.md)). Das Backend
sucht sie bei jeder Vorschau neu, mit dem Konto, wie es gerade ist. „Text“ heißt: Name laut Bank und Verwendungszweck,
ohne Leerraum verglichen, weil CSV und PDF die Leerzeichen verschieden setzen; der eigene Name zählt nicht (BU-5).

| `treffer` | Regel |
|---|---|
| `EINDEUTIG` | gleicher Tag, gleicher Betrag, gleicher Text wie eine Buchung aus einem Auszug oder einer anderen Datei |
| `UNSICHER_SCHON_IMPORTIERT` | gleicher Tag und Betrag, anderer Text |
| `UNSICHER_VON_HAND` | gleicher Betrag wie eine Buchung von Hand, die noch in keinem Auszug steht, ohne Grenze in Tagen; verglichen wird mit allen bis zum letzten Tag des Imports, auch aus früheren Zeiträumen. Bei mehreren gilt die mit dem nächstliegenden Datum, bei gleichem Abstand die frühere |

- **Nach Anzahl:** Jede gelesene Buchung hat höchstens ein Gegenstück, jedes Gegenstück je Datei höchstens eine
  Dublette. Zweimal derselbe Einkauf in der Datei und einmal im Konto ergibt eine Dublette und eine neue Buchung.
  Buchungen derselben Datei sind keine Dubletten voneinander.
- **Mehrere Dateien eines Imports** werden nacheinander verglichen, jede mit dem Konto und den Dateien vor ihr. Vorne
  steht eine Datei mit Saldo, dann eine CSV, dann die, die früher beginnt, dann die früher hochgeladene. Die Dubletten
  bekommt also bei CSV und PDF desselben Monats die Datei ohne Saldo, sonst das PDF. Zusammengeführt gilt der Text der
  Datei, die vorne steht.
- **Zusammenführen:** Es bleibt eine Buchung; sie behält die eigene Bezeichnung und übernimmt Tag und Text aus dem
  Auszug. Eine Buchung von Hand steht danach im Auszug, am Tag der gelesenen Buchung. **Beide behalten:** Die
  gelesene Buchung kommt zusätzlich ins Konto. Widerspricht das dem Saldo der Datei, gleicht ein Ausgleich unter
  `ergaenzt` den Unterschied aus, einer je Unterschied, auch bei überlappenden Auszügen.
- **Datei nur aus Dubletten** (PR-11): Alle ihre Buchungen stehen schon in einem Auszug, im Konto oder in einer
  anderen Datei; Treffer mit Buchungen von Hand zählen dafür nicht. Die SPA warnt, und die Datei ist voreingestellt
  ausgelassen: Ihre Buchungen, ihr Zeitraum und ihr Saldo zählen nicht, ihre Buchungen stehen unter `schonVorhanden`.
  `AUSLASSEN` gibt es nur für eine solche Datei; bei einer anderen gilt stattdessen `ZUSAMMENFUEHREN`.
- **Vervollständigen** (#413): Eine eindeutige Dublette einer Buchung, die schon aus einem Auszug im Konto steht,
  füllt deren leere Buchungstext, Mandat, Referenz und IBAN der Gegenseite, auf „Zusammenführen“ und in einer
  ausgelassenen Datei; vorhandene Werte bleiben. Steht die Buchung in mehreren Dateien, gilt je Angabe die erste in
  der Rangfolge. Unsichere Treffer und „Beide behalten“ vervollständigen nichts, Buchungen von Hand nie. Das
  [Löschen](#import-löschen) des Imports nimmt vervollständigte Angaben nicht zurück: Sie stammen von derselben
  Bankbuchung.
- **Ohne neue Buchung:** Bringt der Import weder neue noch mit einer Buchung von Hand zusammengeführte Buchungen, zählt
  keine seiner Dateien mit Zeitraum und Saldo, auch keine auf `ZUSAMMENFUEHREN`: Es gibt keine Frage nach dem
  Kontostand, keinen neuen Anfangsbestand oder Ausgleich und keine nicht gefundenen Buchungen, der Kontostand danach
  ist der bisherige. Er vervollständigt höchstens Buchungen (`vervollstaendigteBuchungen`).
- „Keine neuen Buchungen“ (PR-14) ist `neueBuchungen` = 0, ohne Zusammenführung mit einer Buchung von Hand und mit
  `vervollstaendigteBuchungen` = 0; mit „Beide behalten“ werden es mehr.

Je Datei in `dubletten` (Schema `DublettendateiAntwort`), z.&nbsp;B. „45 von 48 Buchungen schon vorhanden“:

```json
{
  "id": "1f6b…", "name": "Umsatzanzeige.csv", "buchungen": 48, "dubletten": 45, "auswahl": "ZUSAMMENFUEHREN",
  "nurDubletten": false, "einzelnGewaehlt": true, "einzeln": [ { "position": 7, "auswahl": "BEIDE_BEHALTEN" } ]
}
```

| Feld | Bedeutung |
|---|---|
| `id`, `name` | die Datei wie in `jahre` |
| `buchungen`, `dubletten` | gelesene Buchungen der Datei und wie viele davon Dubletten sind |
| `auswahl` | „für alle“: `ZUSAMMENFUEHREN` (voreingestellt), `BEIDE_BEHALTEN` oder `AUSLASSEN` (nur bei `nurDubletten`, dort voreingestellt) |
| `nurDubletten` | die Datei besteht nur aus Dubletten (PR-11); die SPA warnt |
| `einzelnGewaehlt` | „Einzeln gewählt“: eine Dublette weicht von `auswahl` ab; bei `AUSLASSEN` immer `false` |
| `einzeln` | die gespeicherte Auswahl einzelner Dubletten nach `position`, damit die SPA beim [Speichern](#entscheidungen-speichern) alle mitschicken kann, ohne die Datei aufzuklappen |

#### Dubletten einer Datei

`GET /api/finanzen/importe/{id}/vorschau/dateien/{dateiId}/dubletten` → **200** (Schema `KontoimportDublettenAntwort`):
die einzelnen Dubletten einer Datei, die die SPA erst beim Aufklappen lädt; gerechnet wie die
[Vorschau](#import-vorschau), Zugriff und Fehler ebenso. Eine Datei, die nicht zum Import gehört: **404**
`NICHT_GEFUNDEN`; eine Datei ohne Dubletten hat eine leere Liste.

```json
{
  "dateiId": "1f6b…",
  "name": "Umsatzanzeige.csv",
  "dubletten": [
    {
      "position": 7, "datum": "2026-12-02", "betrag": "-42.00", "nameLautBank": "EVENTIM", "verwendungszweck": "Tickets",
      "treffer": "UNSICHER_VON_HAND", "auswahl": "BEIDE_BEHALTEN",
      "gegenstueck": {
        "buchungId": "6c3e2a51-0f0e-4d6b-9b6e-1d2c3b4a5f60", "herkunft": "VON_HAND", "dateiId": null, "dateiname": null,
        "position": null, "datum": "2026-12-03", "name": "Konzertkarten", "nameLautBank": null, "verwendungszweck": null
      }
    }
  ]
}
```

| Feld | Bedeutung |
|---|---|
| `position` | Stelle der Buchung in der Datei, ab 0; damit wird sie [gespeichert](#entscheidungen-speichern) |
| `datum`, `betrag`, `nameLautBank`, `verwendungszweck` | wie gelesen; `betrag` mit Vorzeichen in der Währung des Kontos |
| `treffer` | siehe [Dubletten](#dubletten) |
| `auswahl` | `ZUSAMMENFUEHREN` oder `BEIDE_BEHALTEN`: die einzeln gewählte, sonst die der Datei. Bei einer ausgelassenen Datei ohne Wirkung |
| `gegenstueck` | wozu sie eine Dublette ist: eine Buchung des Kontos (`buchungId`, `herkunft` `IMPORT` oder `VON_HAND`, `name` der eigene) oder eine Buchung einer anderen Datei des Imports (`dateiId`, `dateiname`, `position`); die übrigen Felder sind dann `null`. `datum`, `nameLautBank`, `verwendungszweck` wie gespeichert oder gelesen; der Betrag ist derselbe |

#### Nicht gefundene Buchungen

`nichtGefunden` (Schema `NichtGefundeneBuchungAntwort`, PR-10, KS-11): Buchungen von Hand, die nach dem Import in
keinem Auszug stehen, an einem Tag, den ein Auszug abdeckt, ein alter oder einer dieses Imports. Zusammengeführte
fehlen, ebenso eine Buchung, deren Dublette auf „Beide behalten“ steht: Jede Buchung von Hand bekommt in einem Import
nur eine Frage, und „Beide behalten“ behält sie schon; sie zählt dann in `abweichungVomAuszug.weitereVonHand`.
Behaltene erscheinen beim nächsten Import wieder, solange sie in keinem Auszug stehen. Nach Tag sortiert.

```json
{ "id": "6c3e…", "datum": "2026-12-08", "betrag": "-15.00", "name": "Kino", "verwendungszweck": null, "auswahl": "BEHALTEN" }
```

| Feld | Bedeutung |
|---|---|
| `id` | die Buchung |
| `datum`, `betrag`, `name`, `verwendungszweck` | wie gespeichert; `betrag` mit Vorzeichen |
| `auswahl` | `BEHALTEN` (voreingestellt) oder `LOESCHEN` („Beim Import löschen“). Gelöscht wird erst bei der [Übernahme](#import-übernehmen); `kontostandDanach` rechnet sofort ohne sie. Behaltene zählen in `kontostandDanach`, nicht in `kontostandLautAuszug` |

### Entscheidungen speichern

`PUT /api/finanzen/importe/{id}/entscheidungen` (CSRF-Token nötig) → **200** mit der neu berechneten
[Vorschau](#import-vorschau). Ersetzt alle gespeicherten Eingaben; die SPA schickt bei jeder Änderung alle, verzögert.
So bleiben sie erhalten, wenn der Nutzer die Seite verlässt. Am Konto ändert sich nichts. Fügt der Nutzer eine Datei
hinzu oder entfernt eine, sind sie verworfen, die nächste Vorschau beginnt neu.

```json
{
  "kontostandAntwort": "NEIN",
  "kontostandBetrag": "1500.00",
  "dateien": [
    { "dateiId": "1f6b…", "auswahl": "ZUSAMMENFUEHREN", "einzeln": [ { "position": 7, "auswahl": "BEIDE_BEHALTEN" } ] }
  ],
  "nichtGefunden": [ { "buchungId": "6c3e…", "auswahl": "LOESCHEN" } ]
}
```

| Feld | Bedeutung |
|---|---|
| `kontostandAntwort` | beim Vergleich `JA` (der berechnete Betrag stimmt) oder `NEIN` (in der Banking-App steht etwas anderes); `null`: keine Antwort. Bei der Frage ohne Bedeutung |
| `kontostandBetrag` | bei der Frage der eingegebene Kontostand, beim Vergleich der Betrag aus der Banking-App; der zählt nur mit `NEIN`. Dezimal-String, auch negativ (**400** `Dezimalzahl`, `Digits` mit 17 Vor- und 2 Nachkommastellen, `Nachkommastellen` der Währung) |
| `dateien` | je Datei die Auswahl bei [Dubletten](#dubletten); fehlt eine Datei, gilt die Voreinstellung. Fehlt das Feld oder ist es `null`, wie leer; ein Eintrag `null` nicht (`NotNull` an `dateien[i]`) |
| `dateien[].dateiId` | Pflicht (`NotNull`); eine Datei, die nicht zum Import gehört, zählt nicht |
| `dateien[].auswahl` | `ZUSAMMENFUEHREN`, `BEIDE_BEHALTEN` oder `AUSLASSEN`; `null`: die Voreinstellung |
| `dateien[].einzeln` | einzelne Dubletten, die abweichen sollen: `position` (Pflicht, ab 0, `NotNull`, `PositiveOrZero`) und `auswahl` (`ZUSAMMENFUEHREN` oder `BEIDE_BEHALTEN`, `NotNull`). Bei „für alle“ schickt die SPA die Datei ohne `einzeln`, sonst bleiben die einzelnen. Eine Stelle ohne Dublette zählt nicht; `null` wie leer, ein Eintrag `null` nicht (`NotNull` an `dateien[i].einzeln[j]`) |
| `nichtGefunden` | je [nicht gefundener Buchung](#nicht-gefundene-buchungen) `buchungId` und `auswahl` (`BEHALTEN` oder `LOESCHEN`), beide Pflicht (`NotNull`); fehlt eine, gilt `BEHALTEN`. Eine Buchung, die nicht dort steht, zählt nicht; `null` wie leer, ein Eintrag `null` nicht (`NotNull` an `nichtGefunden[i]`) |

Gespeichert wird nur, was es im Import gibt: Dateien des Imports, Positionen, die der gelesene Auszug der Datei hat,
und Buchungen von Hand des Kontos. Alles andere fällt ohne Fehler weg. Gibt es eine Datei, eine einzelne Dublette oder
eine Buchung doppelt, gilt die letzte. **409** `IMPORT_NICHT_AENDERBAR` außer in `PRUEFEN`.

### Import übernehmen

`POST /api/finanzen/importe/{id}/uebernahme` (CSRF-Token nötig) → **200**: speichert, was die
[Vorschau](#import-vorschau) zeigt („1.210 Buchungen importieren“, PR-7). Danach stehen Kontostand, `stand` und
Kennzeichen im Konto so da wie in der Vorschau. Die Anfrage (Schema `KontoimportUebernahme`) hat den `buchungsstand`
der Vorschau und alle Felder der [Entscheidungen](#entscheidungen-speichern) mit denselben Regeln. So gilt, was der
Nutzer zuletzt gewählt hat, auch wenn die verzögerte Speicherung noch aussteht:

```json
{
  "buchungsstand": 4,
  "kontostandAntwort": null,
  "kontostandBetrag": "1528.62",
  "dateien": [],
  "nichtGefunden": [ { "buchungId": "6c3e…", "auswahl": "LOESCHEN" } ]
}
```

Zuerst werden die Entscheidungen gespeichert, dann wird geprüft und übernommen. Die Übernahme geschieht in einer
Transaktion, ein Fehler mittendrin lässt Konto und Import unverändert:

- Die neuen Buchungen kommen ins Konto (`herkunft` `IMPORT`). Jede kennt die Auszüge, in denen sie steht, auch
  mehrere; eine auf „Zusammenführen“ gestellte [Dublette](#dubletten) wird keine neue Buchung, sondern steht auch im
  Auszug ihrer Datei.
- Steht eine Buchung, die erst dieser Import ins Konto bringt (neu oder zusammengeführt), in mehreren Dateien, kommen
  Buchungstext, Mandat, Referenz und IBAN der Gegenseite aus allen: je Angabe die erste Datei, die sie nennt, in der
  Rangfolge der Dubletten ([ADR 0051](../entscheidungen/0051-dubletten-beim-kontoimport.md)), z.&nbsp;B. das Mandat
  aus dem PDF zur CSV. Das gilt auch für eine ausgelassene Datei, dort nur für eindeutige Dubletten. Tag, Name laut
  Bank und Verwendungszweck kommen weiter aus der vorderen Datei.
- Eine Buchung von Hand, mit der eine Dublette zusammengeführt wird, ist danach eine aus dem Auszug: Sie behält Name
  und Betrag, Tag, Name laut Bank, Verwendungszweck und die Angaben der [Buchung](#buchung) wie `buchungstext` kommen
  aus dem Auszug. Tag, Name und Verwendungszweck von Hand
  bleiben gespeichert, damit das [Löschen des Imports](#import-löschen) sie wiederherstellt (IL-4). Ihre
  Kategorie bleibt, auch nach dem Löschen des Imports; neue Buchungen aus dem Auszug sind offen. Die
  [Vorschau](#import-vorschau) zeigt keine Kategorien.
- Schon importierte Buchungen bleiben, wie sie sind; nur [vervollständigte](#dubletten) bekommen ihre leeren Angaben
  der Bank gefüllt.
- [Nicht gefundene Buchungen](#nicht-gefundene-buchungen) auf `LOESCHEN` sind gelöscht.
- Anfangs- und Endsaldo jeder einbezogenen Datei sind Salden des Kontos ([Kontostand](#kontostand)), ein in der
  Vorschau eingegebener Betrag als Endsaldo der neuesten Datei. Ein eingegebener Kontostand am selben Tag wie ein
  Saldo aus einem Auszug oder davor zählt nicht mehr (KS-12).
- Die hochgeladenen Dateien und die gelesenen Buchungen sind gelöscht. Es bleiben Name, Größe und Ergebnis jeder
  Datei und von jedem Auszug sein Zeitraum (`abgedeckteZeitraeume`), bei einer CSV ohne Zeitraum der ihrer Buchungen.
  Ausgelassene Dateien haben danach keinen Auszug.
- Der Import ist `UEBERNOMMEN` mit dem Zeitpunkt der Übernahme, der `buchungsstand` des Kontos steigt. Ein neuer
  Import lässt sich anlegen (LE-5).
- Hat der Import nur vervollständigt (ohne neue oder zusammengeführte Buchung), zählt keiner seiner Auszüge, und er ist
  danach gelöscht, statt unter [Importe](#importe-auflisten) zu stehen; `id` in der Antwort ist `null`. Kontostand
  und Stand bleiben, der `buchungsstand` steigt, weil sich Buchungen geändert haben. Regeln laufen dabei nicht.

Antwort (Schema `KontoimportUebernahmeAntwort`):

```json
{ "id": "8c1d…", "bankkontoId": "3d0f…", "buchungen": 1210, "vervollstaendigteBuchungen": 0, "ausgelassen": 2, "nurDubletten": 1 }
```

| Feld | Bedeutung |
|---|---|
| `id` | der übernommene Import; `null`, wenn er nur vervollständigt hat und deshalb gelöscht ist |
| `buchungen` | neue Buchungen im Konto, wie `neueBuchungen` der Vorschau |
| `vervollstaendigteBuchungen` | vorhandene Buchungen mit gefüllten Angaben der Bank, wie in der Vorschau |
| `ausgelassen` | Dateien, die nicht gelesen wurden (`ausgelassen` der Vorschau) |
| `nurDubletten` | Dateien auf `AUSLASSEN` bei den [Dubletten](#dubletten), meist welche aus lauter Dubletten |

Fehler, in dieser Reihenfolge geprüft. Die Entscheidungen aus der Anfrage sind dann trotzdem gespeichert, damit die
neue Vorschau sie zeigt; am Konto ändert sich nichts:

- **400** `VALIDIERUNG` wie beim [Speichern](#entscheidungen-speichern), dazu `NotNull` an `buchungsstand`.
- **409** `IMPORT_NICHT_AENDERBAR` außer in `PRUEFEN`, auch bei einem schon übernommenen Import.
- **409** `VORSCHAU_VERALTET`, wenn sich das Konto seit der Vorschau geändert hat (`buchungsstand` ist ein anderer,
  PR-12). Die SPA ruft die Vorschau neu ab.
- **400** `VALIDIERUNG`, wenn die [Frage nach dem Kontostand](#frage-nach-dem-kontostand) offen ist: `NotNull` an
  `kontostandBetrag` bei einer Pflichtfrage ohne Betrag und bei `NEIN` ohne Betrag, an `kontostandAntwort` bei einem
  Pflichtvergleich ohne Antwort.
- **409** `KEINE_NEUEN_BUCHUNGEN`, wenn weder eine neue noch eine mit einer Buchung von Hand zusammengeführte Buchung
  dazukäme und nichts vervollständigt würde (PR-14): Der Import bliebe ohne Wirkung. Die SPA bietet dann
  „Verwerfen“ an.

Zwei Übernahmen desselben Imports laufen nacheinander, die zweite bekommt `IMPORT_NICHT_AENDERBAR`. Eine Buchung
von Hand während der Übernahme wartet auf sie.

### Import verwerfen

`DELETE /api/finanzen/importe/{id}` (CSRF-Token nötig) → **204**, auch während gelesen wird (LE-3). Der Import und
seine Dateien sind gelöscht. Einen übernommenen Import löscht derselbe Endpunkt mit seinen Buchungen
([Import löschen](#import-löschen)).

### Importe auflisten

`GET /api/finanzen/bankkonten/{bankkontoId}/importe` → **200** mit den übernommenen Importen des Kontos, der neueste
zuerst (IL-1, Schema `UebernommenerImportAntwort`). Die Liste ist vollständig, „Ältere Importe anzeigen“ (IL-2) blendet
nur die SPA ein; es sind wenige im Jahr. Offene Importe fehlen, ohne Importe ist sie leer.

```json
[
  {
    "id": "8c1d…", "uebernommenAm": "2026-12-20T09:30:00Z", "dateiname": "Umsatzanzeige.csv", "dateien": 1,
    "buchungen": 1210, "von": "2026-01-02", "bis": "2026-11-28"
  }
]
```

| Feld | Bedeutung |
|---|---|
| `uebernommenAm` | wann der Import übernommen wurde, das Datum der Rückfrage „Import vom 20.12.2026 löschen?“ |
| `dateiname` | der Name der Datei, wenn genau eine zählt; sonst `null`, dann nennt die SPA `dateien` |
| `dateien` | Dateien, deren Auszug im Konto zählt; ausgelassene und unlesbare fehlen |
| `buchungen` | Buchungen, die jetzt in den Auszügen des Imports stehen, auch zusammengeführte und solche, die schon vorher im Konto standen; jede einmal. Weicht deshalb von `buchungen` der [Übernahme](#import-übernehmen) ab und sinkt, wenn ein Import gelöscht wird, mit dem er sich überschneidet |
| `von`, `bis` | erster und letzter Tag seiner Auszüge, beide eingeschlossen; Lücken dazwischen zeigt `abgedeckteZeitraeume` am [Konto](#bankkonto-abrufen) |

### Import löschen

`DELETE /api/finanzen/importe/{id}` (CSRF-Token nötig, ohne `version`) → **204**: löscht einen übernommenen Import als
Ganzes, sofort (IL-3). In einer Transaktion, wie bei der [Übernahme](#import-übernehmen) mit gesperrtem Konto
([ADR 0053](../entscheidungen/0053-import-als-ganzes-loeschen.md)):

- Buchungen, die in keinem anderen Import stehen, sind gelöscht, mit ihren eigenen Namen und Kategorien (IL-7). Steht eine auch in
  einem anderen Import, bleibt sie (IL-5).
- Eine Buchung von Hand, die bei der Übernahme zusammengeführt wurde, ist wieder eine von Hand, mit Tag, Name und
  Verwendungszweck von Hand und ohne Buchungstext, Mandat, Referenz und IBAN der Gegenseite (IL-4), sobald sie in
  keinem Import mehr steht.
- Die Salden seiner Auszüge sind gelöscht, auch ein bei diesem Import eingegebener Kontostand (IL-7). Ein
  eingegebener Kontostand, den sie ersetzt haben (KS-12), zählt wieder.
- Bleiben Buchungen, aber weder ein Auszug noch ein Kontostand vor der ersten Buchung, wird der Kontostand am Tag vor
  der ersten verbliebenen Buchung zu diesem (BE-6, `eingegebenerKontostand`). Bleibt keine Buchung, hat das Konto
  keinen Kontostand mehr.
- Kontostand, `stand`, Anfangsbestand und Ausgleiche werden neu berechnet (IL-6). Der Kontostand ändert sich nur,
  wenn der Import den neuesten Saldo hatte. Dateien und Auszüge sind gelöscht, der `buchungsstand` steigt; die
  [Vorschau](#import-vorschau) eines offenen Imports am Konto ist danach veraltet (`VORSCHAU_VERALTET`). Hatte das
  Konto keinen anderen Import, lässt sich die IBAN wieder ändern (KB-8).

Buchungen von Hand, die bei der Übernahme auf „Beim Import löschen“ standen (KS-11), kommen nicht zurück.

Die Rückfrage („5 Buchungen werden für alle in deinem Haushalt gelöscht, 2 von Hand erfasste bleiben. Dein
Kontostand ändert sich dadurch von 2.480,50&nbsp;€ auf 3.780,65&nbsp;€.“) holt die SPA vorher mit
`GET /api/finanzen/importe/{id}/loeschvorschau`, das nichts ändert und genauso rechnet (Schema
`KontoimportLoeschvorschauAntwort`):

```json
{
  "geloeschteBuchungen": 5,
  "wiederhergestellteBuchungen": 2,
  "kategorienVonHand": 1,
  "kontostandVorher": { "wert": "2480.50", "waehrung": "EUR" },
  "kontostandNachher": { "wert": "3780.65", "waehrung": "EUR" },
  "einzigerImport": false
}
```

| Feld | Bedeutung |
|---|---|
| `geloeschteBuchungen` | Buchungen, die gelöscht werden |
| `wiederhergestellteBuchungen` | zusammengeführte Buchungen von Hand, die bleiben und wieder von Hand sind; sie behalten ihre Kategorie |
| `kategorienVonHand` | davon `geloeschteBuchungen` mit einer Kategorie von Hand (`kategorieHerkunft` `VON_HAND`): Die Rückfrage warnt, dass sie verloren gehen (AN-18). Kategorien von Regeln zählen nicht |
| `kontostandVorher`, `kontostandNachher` | Kontostand jetzt und danach; sind sie gleich, zeigt die SPA „Dein Kontostand bleibt gleich.“ `kontostandNachher` ist `null`, wenn das Konto danach keinen Kontostand hat |
| `einzigerImport` | es ist der einzige übernommene Import des Kontos: „Danach gibt es für dieses Konto keinen Auszug mehr.“ |

**409** `IMPORT_NICHT_AENDERBAR` bei der Vorschau eines offenen Imports: Den [verwirft](#import-verwerfen) man.
**403** und **404** wie beim [Kontoimport](#kontoimport) für alle drei Endpunkte.
