# Finanzen

Endpunkte des Moduls Finanzen für die SPA. Was für alle Endpunkte gilt (Anmeldung, Fehlerantworten, Feldregeln,
Datenformate, Methoden und `version`), steht in der [API](../api.md).

Komponente `FINANZUEBERSICHT`. Datumsangaben und Beträge im Format aus
[Geldbeträge und Datum](../api.md#geldbeträge-und-datum). Die Fachbegriffe und ihre Namen in Code, API und Datenbank
stehen im [Glossar](../glossar.md#finanzen). Die Anforderungen (KA-…, FÜ-…, HR-…) stammen aus der
[Spec der Finanzübersicht](https://claude.ai/artifact/LfNRm15WWtE31wg5cuLRfj).

## Fehlercodes

Zusätzlich zu den [allgemeinen Codes](../api.md#fehlerantworten):

| `code`             | Status | Bedeutung                                                                                     |
|--------------------|--------|-----------------------------------------------------------------------------------------------|
| `NUR_FUER_INHABER` | 403    | eigenes Konto eines anderen Mitglieds, das für den Haushalt sichtbar ist: nur ansehen, siehe [Sichtbarkeit](#sichtbarkeit) |

Die Regeln in `felder` bei `VALIDIERUNG` stehen beim jeweiligen Endpunkt.

## Sichtbarkeit

Jedes Bankkonto hat einen **Inhaber** (`inhaberId`, die Keycloak-ID eines Mitglieds; `null` = gemeinsam) und eine
**Sichtbarkeit** (`sichtbarFuerHaushalt`). Ein Nutzer sieht eigene, gemeinsame und für den Haushalt freigegebene Konten.
Ein privates Konto eines anderen Mitglieds gibt es für ihn nicht: Es fehlt in jeder Liste, in der Auswahl der Banken
und im [Datenexport](../api.md#daten-exportieren), sein Abruf ergibt **404** `NICHT_GEFUNDEN` wie ein Konto eines
fremden Haushalts.

Ändern und löschen darf ein Nutzer eigene und gemeinsame Konten (HR-1, HR-2). Ein für den Haushalt sichtbares
eigenes Konto eines anderen Mitglieds sieht er nur an (HR-3): [Ändern](#bankkonto-ändern) und
[Löschen](#bankkonto-löschen) ergeben **403** `NUR_FUER_INHABER`.

Vorerst besteht jeder Haushalt aus einer Person (HR-9): Ein neues Konto gehört immer dem, der es anlegt, und ist
privat. Die Anfrage nimmt Inhaber und Sichtbarkeit noch nicht an; das kommt mit mehreren Mitgliedern
([#15](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/15)).

## Banken

`GET /api/finanzen/banken` liefert die Auswahl für „Konto anlegen“ (KA-3): erst die bekannten Banken in fester
Reihenfolge, dann die anderen Banken aus den Konten, die der Nutzer sieht, alphabetisch.

```json
[
  { "schluessel": "ING", "name": "ING", "lesbareFormate": [] },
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
gleichzeitig dieselbe IBAN an, antwortet das Backend dem zweiten mit **409** `KONFLIKT`.

## Antwort

Ein Bankkonto (Schema `BankkontoAntwort`), so auch in [auflisten](#bankkonten-auflisten). Das einzelne Konto hat
weitere Felder, siehe [Bankkonto abrufen](#bankkonto-abrufen):

```json
{
  "id": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "version": 0,
  "bank": { "schluessel": "ING", "name": "ING", "lesbareFormate": [] },
  "name": "Rücklagen",
  "kontotyp": "TAGESGELD",
  "waehrung": "EUR",
  "iban": "DE41500105170123456789",
  "zinssatz": "2.25",
  "inhaberId": "0b7e5e8c-2a4f-4f39-9a51-6f0d2c7c1e2a",
  "sichtbarFuerHaushalt": false,
  "kontostand": null,
  "stand": null,
  "buchungenVonHand": 0
}
```

| Feld | Bedeutung |
|---|---|
| `bank` | die [Bank](#banken) wie in der Auswahl |
| `name`, `kontotyp`, `waehrung`, `zinssatz` | wie beim [Anlegen](#bankkonto-anlegen); die IBAN bereinigt |
| `inhaberId` | Keycloak-ID des Inhabers, `null` = gemeinsames Konto ([Sichtbarkeit](#sichtbarkeit)) |
| `sichtbarFuerHaushalt` | ob andere Mitglieder ein eigenes Konto sehen; gemeinsame sind immer `true` |
| `kontostand` | Summe aller Buchungen (Schema `Betrag`, in der Währung des Kontos); `null` ohne Buchungen, dann zeigt die SPA „–“ und „Noch keine Buchungen“ (FÜ-8) |
| `stand` | Tag, bis zu dem der letzte Kontoauszug reicht; `null` ohne Kontoauszug |
| `buchungenVonHand` | Anzahl der Buchungen von Hand nach `stand` („+ 1 Buchung von Hand“) |

Buchungen gibt es erst mit [#320](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/320); bis dahin sind
`kontostand` und `stand` immer `null` und `buchungenVonHand` ist `0`. Die Felder stehen schon in der Antwort, damit
sich ihre Form nicht ändert.

## Bankkonten auflisten

`GET /api/finanzen/bankkonten` liefert die sichtbaren Konten nach Bank gruppiert (FÜ-1), ohne Konten eine leere
Liste. Die Banken stehen alphabetisch nach `name` (ohne Groß- und Kleinschreibung und Akzente), darin die Konten nach
`name`:

```json
[
  { "bank": { "schluessel": "DEUTSCHE_BANK", "name": "Deutsche Bank", "lesbareFormate": [] },
    "bankkonten": [ { "id": "…", "name": "Gehalt", "…": "…" } ] },
  { "bank": { "schluessel": "ING", "name": "ING", "lesbareFormate": [] },
    "bankkonten": [ { "id": "…", "name": "Haushaltskonto", "…": "…" }, { "id": "…", "name": "Rücklagen", "…": "…" } ] }
]
```

Jedes Konto wie in der [Antwort](#antwort).

## Bankkonto abrufen

`GET /api/finanzen/bankkonten/{id}` → das Konto für Kontoseite und „Konto bearbeiten“ (Schema
`BankkontoDetailsAntwort`): alle Felder der [Antwort](#antwort) und dazu

```json
{
  "id": "3d0f3f0c-7a51-4d77-9a6c-5b2b9e0d6c11",
  "…": "…",
  "buchungenVonHand": 0,
  "waehrungAenderbar": true,
  "ibanAenderbar": true,
  "anzahlBuchungen": 0
}
```

| Feld | Bedeutung |
|---|---|
| `waehrungAenderbar` | `false`, sobald das Konto Buchungen oder einen offenen Import hat (KB-4); die SPA sperrt dann das Feld |
| `ibanAenderbar` | `false`, solange es einen Import gibt, auch einen offenen (KB-8). Sind alle Importe gelöscht, wieder `true` |
| `anzahlBuchungen` | Anzahl der Buchungen für die Rückfrage beim [Löschen](#bankkonto-löschen) (KB-6), ohne Anfangsbestand und Ausgleich |

Die Liste hat diese Felder nicht, damit sie nicht je Konto zählen muss. Bis es Buchungen
([#320](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/320)) und Importe
([#322](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/322),
[#325](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/325)) gibt, ist nichts gesperrt und
`anzahlBuchungen` ist `0`.

Unbekannte ID, Konto eines anderen Haushalts oder privates Konto eines anderen Mitglieds: **404** `NICHT_GEFUNDEN`.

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
  "zinssatz": "2.25"
}
```

Die eigene IBAN ist nicht `IbanVergeben`. Inhaber und Sichtbarkeit bleiben, wie sie sind
([Sichtbarkeit](#sichtbarkeit)). Zusätzlich zu den Regeln beim Anlegen:

| Regel | Feldfehler |
|---|---|
| eine gesperrte Angabe (`waehrungAenderbar` bzw. `ibanAenderbar` ist `false`) bleibt, wie sie ist; die IBAN zählt in bereinigter Form | `NichtAenderbar` an `waehrung` bzw. `iban`; dann entfallen die übrigen Prüfungen der IBAN |

Veraltete `version`: **409** `KONFLIKT`. Sichtbares eigenes Konto eines anderen Mitglieds: **403**
`NUR_FUER_INHABER`. Sonst nicht sichtbar: **404** `NICHT_GEFUNDEN`.

## Bankkonto löschen

`DELETE /api/finanzen/bankkonten/{id}?version=<version>` (CSRF-Token nötig) → **204**. Löscht das Konto endgültig
mit allen Buchungen, Kontoauszügen und Importen, auch einem offenen (KB-6). Die Rückfrage der SPA nennt
`anzahlBuchungen` aus dem [Abrufen](#bankkonto-abrufen).

Veraltete `version`: **409** `KONFLIKT`, das Konto bleibt. **403** und **404** wie beim [Ändern](#bankkonto-ändern),
auch für ein schon gelöschtes Konto.
