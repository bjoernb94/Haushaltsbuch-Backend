# Verträge

Endpunkte des Moduls Verträge für die SPA. Was für alle Endpunkte gilt (Anmeldung, Fehlerantworten, Feldregeln,
Datenformate, Methoden und `version`), steht in der [API](../api.md).

Komponente `VERTRAGSUEBERSICHT`. Datumsangaben und Beträge im Format aus
[Geldbeträge und Datum](../api.md#geldbeträge-und-datum). Die Fachbegriffe und ihre Namen in Code, API und Datenbank
stehen im [Glossar](../glossar.md#verträge); „Vertragsübersicht“ meint dort die Komponente, die Kennzahlen heißen
[Übersicht der Verträge](#übersicht-der-verträge).

## Fehlercodes

Zusätzlich zu den [allgemeinen Codes](../api.md#fehlerantworten):

| `code`                          | Status | Bedeutung                                                             |
|---------------------------------|--------|-----------------------------------------------------------------------|
| `WIEDERAUFNAHME_NICHT_MOEGLICH` | 409    | Vertrag ist weder gekündigt noch beendet, siehe [Wieder aufnehmen](#wieder-aufnehmen) |

Die Regeln in `felder` bei `VALIDIERUNG` stehen beim jeweiligen Endpunkt.

## Kategorien

Verträge nutzen den [Kategorienkatalog](kategorien.md) des Haushalts. Ein Vertrag bekommt nur eine Kategorie mit
`fuerVertraege`, die nicht ausgeblendet ist; eine ausgeblendete behält er, wenn er sie schon hat.

`GET /api/vertraege/kategorien` liefert die Auswahlliste für das Vertragsformular der heutigen SPA, in der Reihenfolge
des Katalogs:

```json
[{ "id": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b", "schluessel": "VERSICHERUNG", "name": null, "farbe": "TUERKIS" }]
```

Sie enthält, was für Verträge gilt und nicht ausgeblendet ist, ohne die Standardkategorien, für die die heutige SPA
noch keinen Text hat: also nur die Schlüssel `STREAMING_ABOS`, `SOFTWARE_APPS`, `VERSICHERUNG`,
`MOBILFUNK_INTERNET`, `MITGLIEDSCHAFTEN`, `GEBUEHREN_BEITRAEGE`, `SONSTIGES` und eigene Kategorien (mit `name`). Die
IDs gehören dem Haushalt, dieselbe Standardkategorie hat in jedem Haushalt eine andere. Der Endpunkt entfällt, sobald
die SPA den Katalog nutzt ([#416](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/416)).

## Vertrag anlegen

`POST /api/vertraege` (CSRF-Token nötig) → **201** mit `Location` und dem Vertrag:

```json
{
  "anbieter": "Musterversicherung AG",
  "bezeichnung": "Kfz-Versicherung",
  "kategorieId": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b",
  "vertragsnummer": "KFZ-4711-23",
  "waehrung": "EUR",
  "preise": [
    { "gueltigAb": "2023-01-01", "betrag": "549.00" },
    { "gueltigAb": "2026-01-01", "betrag": "586.80" }
  ],
  "zahlweise": "JAEHRLICH",
  "zahlungsweg": "LASTSCHRIFT",
  "anteilProzent": null,
  "einmalkosten": [
    { "bezeichnung": "Anschlussgebühr", "betrag": "49.00", "faelligAm": "2023-01-15" }
  ],
  "preissteigerung": { "art": "PROZENT", "prozent": "2.5", "betrag": null, "rhythmus": "JAEHRLICH", "naechsteAm": "2027-01-01" },
  "preisgarantieBis": null,
  "erinnerungSonderkuendigung": true,
  "kuendbar": true,
  "beginn": "2023-01-01",
  "laufzeitende": "2023-12-31",
  "verlaengerung": "ZWOELF_MONATE",
  "kuendigungsfristMonate": 1,
  "gekuendigtZum": null,
  "notiz": null
}
```

| Feld | Pflicht | Werte und Regeln |
|---|---|---|
| `anbieter` | ja | höchstens 200 Zeichen |
| `bezeichnung` | nein | höchstens 200 Zeichen; leer = die SPA zeigt den Anbieter |
| `kategorieId` | ja | Kategorie aus dem Katalog des Haushalts mit `fuerVertraege`, nicht ausgeblendet (außer der Vertrag hat sie schon), siehe [Kategorien](#kategorien); sonst Feldfehler `Unbekannt` |
| `vertragsnummer` | nein | höchstens 100 Zeichen |
| `waehrung` | ja | Währung aller Beträge des Vertrags ([ADR 0030](../entscheidungen/0030-waehrung-je-haushalt.md)), Schema `Waehrung` (sonst Feldfehler `ErlaubteWaehrung`, `parameter.waehrungen`); die SPA belegt neue Verträge mit der Währung des Haushalts vor. Alle Beträge sind Dezimal-Strings ([Geldbeträge](../api.md#geldbeträge-und-datum)) in dieser Währung, mit höchstens 2 Nachkommastellen (`Digits`) und nicht mehr, als die Währung hat (`Nachkommastellen`, z.&nbsp;B. keine bei `ISK`). Beim [Ändern](#vertrag-ändern) wird nichts umgerechnet |
| `preise` | ja | 1–1200 Einträge `{ gueltigAb, betrag, automatisch }` in beliebiger Reihenfolge, siehe [Preise](#preise) |
| `zahlweise` | ja | `MONATLICH`, `VIERTELJAEHRLICH`, `HALBJAEHRLICH`, `JAEHRLICH` |
| `zahlungsweg` | nein | `LASTSCHRIFT`, `KREDITKARTE`, `PAYPAL`, `WERO`, `UEBERWEISUNG`, `DAUERAUFTRAG` |
| `anteilProzent` | nein | eigener Anteil an einem geteilten Vertrag, z.&nbsp;B. `"50"` oder `"33.3"`; leer = 100&nbsp;%. Dezimal-String von 1 bis 100 mit höchstens einer Nachkommastelle (Feldfehler `Dezimalzahl`, `DecimalMin`, `DecimalMax`, `Digits`). Gespeichert wie eingegeben, auch `100`; die Antwort liefert ihn mit einer Nachkommastelle (`"50.0"`). Übersichten zählen nur diesen Anteil der Kosten, siehe [Antwort](#antwort) |
| `einmalkosten` | ja | 0–100 Einträge `{ bezeichnung, betrag, faelligAm }` in beliebiger Reihenfolge, leer `[]`; siehe [Einmalkosten](#einmalkosten) |
| `preissteigerung` | nein | „Preis steigt regelmäßig“, `null` wenn nicht; siehe [Preissteigerung](#preissteigerung) |
| `preisgarantieBis` | nein | bis einschließlich dieses Tages erhöht die [Preissteigerung](#preissteigerung) nicht, auch vergangene Termine nicht; auch ohne `preissteigerung` erlaubt (dann nur gespeichert) |
| `erinnerungSonderkuendigung` | ja | „Vor jeder Preiserhöhung daran erinnern“, im Formular standardmäßig `true`. Wird vorerst nur gespeichert, die Erinnerung selbst kommt mit den zentralen Meldungen ([Frontend #49](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/49)) |
| `kuendbar` | ja | `false` z.&nbsp;B. für den Rundfunkbeitrag: `verlaengerung` und `kuendigungsfristMonate` werden nicht gespeichert, `beginn` und `laufzeitende` bleiben (z.&nbsp;B. „seit 2013“) |
| `beginn` | ja | Vertragsbeginn und **Anker des Zahlungsrhythmus**: ab diesem Tag wird im Takt der Zahlweise abgebucht (wann der Anbieter genau abbucht, erfasst der Nutzer nicht); liegt er nach heute, ist der Vertrag `NICHT_BEGONNEN` |
| `laufzeitende` | nein | nicht vor `beginn` (Feldfehler `LaufzeitendeNachBeginn` an `laufzeitende`, `parameter.beginn`) |
| `verlaengerung` | nein | nach dem Laufzeitende: `ZAHLUNGSINTERVALL`, `MONATLICH`, `ZWOELF_MONATE`, `KEINE` |
| `kuendigungsfristMonate` | nein | 0–24 |
| `gekuendigtZum` | nein | gesetzt = gekündigt; ein vergangenes Datum erfasst einen beendeten Vertrag, eines vor `beginn` einen stornierten (wird nicht abgelehnt, weil trotzdem Einmalkosten anfallen können) |
| `notiz` | nein | höchstens 1000 Zeichen |

Alle Datumsfelder in der Form `JJJJ-MM-TT` (Feldfehler `Datum`) und zwischen `1900-01-01` und `2199-12-31`
(Feldfehler `PlausiblesDatum`), siehe [Geldbeträge und Datum](../api.md#geldbeträge-und-datum). Leere Texte werden `null` (siehe [Texte](../api.md#texte)). Einen **Status** schickt die SPA nicht mit; er wird
berechnet (siehe unten).

<a id="vertragsregeln"></a>**Regeln über mehrere Felder** (in den Tabellen zu [Preisen](#preise),
[Einmalkosten](#einmalkosten), [Preissteigerung](#preissteigerung) und
[Unterbrechungen](#vertrag-ändern)) prüft der Vertrag bei jedem Speichern: Anlegen, Ändern,
[Wiederaufnahme](#wieder-aufnehmen) und beim Anlegen [fälliger Stufen](#faellige-stufen); die [Vorschau](#vorschau)
prüft dieselben. Er prüft die Preise sortiert, `feld` nennt trotzdem die Position in der Anfrage (bei
gleichen Einträgen ist die spätere Wiederholung der Fehler). Verletzt eine Stufe, die erst dieses Speichern anlegt,
eine Regel, hängt der Fehler am auslösenden Feld (`beginn`). Verstöße in
gespeicherten Angaben (Altdaten, neue Regel) fallen bei jedem Speichern auf, auch wenn sonst nichts geändert ist.

### Preise

Ein Vertrag hat eine Liste von Preisen mit Gültigkeitsdatum, z.&nbsp;B. frühere Preise, angekündigte
Erhöhungen oder Aktionspreise. Jeder Eintrag hat ein `gueltigAb`, der früheste genau den `beginn`, keiner nach dem
letzten Vertragstag. Ein Preis gilt von seinem `gueltigAb` bis zum nächsten Eintrag. So hat jede Abbuchung einen
Preis: Abbuchungen beginnen am `beginn`, und Preise gelten nach Kalender, auch in Unterbrechungen.

`betrag` in der [Antwort](#antwort) ist der **aktuelle Preis**: der heute gültige, bei einem beendeten Vertrag der
an seinem letzten Tag gültige; beginnt der Vertrag erst in
der Zukunft, der erste Eintrag. Ist seit dem letzten Speichern eine Stufe der Preissteigerung fällig geworden, ist
es diese (`betragErrechnet`, siehe [Fällige Stufen](#faellige-stufen)).

`automatisch` (`true`/`false`, fehlt = `false`) kennzeichnet einen Eintrag, den das Backend aus der
[Preissteigerung](#preissteigerung) angelegt hat. Die SPA schickt ihn beim Ändern unverändert zurück; ob er bleibt,
entscheidet das Backend: nur wenn es einen gespeicherten automatischen Eintrag mit gleichem `gueltigAb` und gleichem
`betrag` gibt. Ein geänderter Eintrag (oder einer, den das Backend nicht kennt) wird als eingetragener Preis
gespeichert, ohne Fehler. Sonst sind automatische Einträge normale Preise: Der Nutzer kann sie ändern und löschen,
und es gelten dieselben Regeln (z.&nbsp;B. `PreisNichtVorBeginn`, wenn der Beginn hinter sie verschoben wird).

| Regel | Feldfehler (an `preise[i]…`, `i` = Position in der Anfrage) |
|---|---|
| mindestens ein, höchstens 1200 Einträge (genug für automatische Stufen, vierteljährlich von 1900 bis 2199) | `NotEmpty` bzw. `Size` an `preise` |
| `gueltigAb` bei jedem Eintrag | `NotNull` an `preise[i].gueltigAb` |
| kein `gueltigAb` doppelt (die spätere Wiederholung ist der Fehler) | `GueltigAbEindeutig` an `preise[i].gueltigAb` |
| kein `gueltigAb` vor `beginn`, auch wenn der Beginn später nach hinten verschoben wird | `PreisNichtVorBeginn` an `preise[i].gueltigAb`, `parameter.beginn` |
| kein `gueltigAb` nach dem letzten Vertragstag (`gekuendigtZum` bzw. Laufzeitende bei Verlängerung `KEINE`, das frühere; am letzten Tag gilt ein Preis noch), auch wenn die Kündigung später vor bestehende Preise rückt, auch automatische; der Nutzer entfernt sie dann. Ein stornierter Vertrag behält seinen Preis ab `beginn` | `PreisNichtNachVertragsende` an `preise[i].gueltigAb`, `parameter.vertragsende` |
| der früheste Eintrag gilt genau ab `beginn`, nicht später (davor meldet `PreisNichtVorBeginn`) | `ErsterPreisAbBeginn` an `preise[i].gueltigAb` dieses Eintrags, `parameter.beginn` |
| `betrag` bei jedem Eintrag, Dezimal-String größer 0, höchstens 2 Nachkommastellen | `NotNull`, `Dezimalzahl`, `Positive` bzw. `Digits` an `preise[i].betrag` |
| `betrag` mit höchstens so vielen Nachkommastellen wie die `waehrung` (2, bei `ISK` 0), auch automatische Stufen | `Nachkommastellen` an `preise[i].betrag`, `parameter.stellen` |

Dazu wie bei jedem Datum `PlausiblesDatum` an `preise[i].gueltigAb`. Die Antwort liefert `preise` sortiert nach
`gueltigAb`, jeden Eintrag mit `art`:

| `art` | Eintrag |
|---|---|
| `FRUEHER` | vor dem aktuellen |
| `AKTUELL` | genau einer: der, aus dem `betrag` stammt (ist `betrag` errechnet, der, auf dem er aufbaut) |
| `ANGEKUENDIGT` | nach dem aktuellen, beginnt spätestens am letzten Vertragstag |

Damit trennt die SPA im Formular „Betrag“ von den übrigen Preisen und beschriftet die Preisliste („aktuell“,
„angekündigt“), ohne mit dem Datum des Browsers zu vergleichen. Bei einem beendeten Vertrag
ist der zuletzt gezahlte `AKTUELL`. `art` wird beim Ändern ignoriert.

### Einmalkosten

Einmalige Kosten wie Anschlussgebühr, Aufnahmegebühr oder Hardware. Sie zählen **nicht** zu den laufenden Kosten
(`kostenProMonat`, `kostenImJahr`), sondern stehen getrennt in `berechnet.einmalkosten` und in der
[Übersicht](#übersicht-der-verträge). `einmalkosten` ist Pflicht, damit ein `PUT` ohne das Feld sie nicht still löscht;
ohne Einmalkosten schickt die SPA `[]`. Fällig vor `beginn` oder nach dem Vertragsende ist erlaubt (z.&nbsp;B.
vorab bezahlte Hardware); gleiche Einträge auch (zwei Geräte am selben Tag).

| Regel | Feldfehler (an `einmalkosten[i]…`, `i` = Position in der Anfrage) |
|---|---|
| Liste angegeben, höchstens 100 Einträge | `NotNull` bzw. `Size` an `einmalkosten` |
| `bezeichnung` („Wofür“) angegeben, höchstens 200 Zeichen | `NotNull` bzw. `Size` an `einmalkosten[i].bezeichnung` |
| `betrag` angegeben, Dezimal-String größer 0, höchstens 2 Nachkommastellen | `NotNull`, `Dezimalzahl`, `Positive` bzw. `Digits` an `einmalkosten[i].betrag` |
| `betrag` mit höchstens so vielen Nachkommastellen wie die `waehrung` | `Nachkommastellen` an `einmalkosten[i].betrag`, `parameter.stellen` |
| `faelligAm` angegeben | `NotNull` an `einmalkosten[i].faelligAm` |

Dazu `PlausiblesDatum` an `einmalkosten[i].faelligAm`. Die Antwort liefert `einmalkosten` sortiert nach
`faelligAm`, dann `bezeichnung`.

### Preissteigerung

Die Regel, nach der ein Vertrag regelmäßig teurer wird: `{ art, prozent, betrag, rhythmus, naechsteAm }`. Daraus
legt das Backend beim Speichern die **fälligen Stufen** als Preise an und rechnet eine **Prognose** (siehe
[Antwort](#antwort)).

- **Termine:** von `naechsteAm` aus im Rhythmus, immer von dort gezählt; liegt `naechsteAm` auf einem Monatsletzten,
  bleiben auch die weiteren am Monatsletzten (30.04. vierteljährlich → 31.07., 31.10., 31.01.). Termine bis
  einschließlich `preisgarantieBis` erhöhen nicht, übersprungene Termine erhöhen nichts.
- **Schritte:** Jeder Schritt wird kaufmännisch auf Cent gerundet, der nächste rechnet mit dem gerundeten Preis
  weiter ([ADR 0011](../entscheidungen/0011-rundung-von-geldbetraegen.md)): 100&nbsp;€ + 2,5&nbsp;% =
  102,50&nbsp;€, + 2,5&nbsp;% = 105,06&nbsp;€.
- <a id="faellige-stufen"></a>**Fällige Stufen:** Beim Anlegen und Ändern legt das Backend jeden Termin bis
  einschließlich heute (bei einem beendeten Vertrag bis zu seinem letzten Tag) als Preis mit `automatisch: true` an
  ([ADR 0022](../entscheidungen/0022-automatische-preiserhoehungen-speichern.md)). Die Stufen setzen beim letzten
  Eintrag bis heute an (dem Ausgangseintrag, eingetragen oder automatisch) und beginnen am ersten Termin danach.
  Angekündigte Einträge zählen dafür nicht: Bei einem Vertrag ab 2021 mit einem angekündigten Preis 2027 entstehen
  die Stufen bis heute trotzdem. Zwischen zwei Einträgen vor heute rechnet die Regel nicht; eine Lücke dort ist
  gewollt.
- <a id="betrachtet-bis"></a>**Gelöschte Stufen bleiben gelöscht:** Jedes Speichern mit Regel merkt sich in
  `preissteigerungBetrachtetBis` den Tag, bis zu dem es die Termine betrachtet hat (heute, bei einem beendeten Vertrag
  sein letzter Tag; der Wert wird nur später). Ein Termin bis dahin entsteht nie wieder, auch nicht die neueste Stufe
  oder alle, wenn der Nutzer sie gelöscht hat: Löschen heißt „an diesem Termin keine Erhöhung“, die Prognose rechnet
  vom letzten verbliebenen Eintrag weiter. Ohne Regel bleibt der Wert, wie er ist; ein Vertrag, der erst später eine
  Regel bekommt, erhält also alle Stufen seit Beginn, aus- und wieder eingeschaltet dagegen keine gelöschten.
- **Regel geändert oder entfernt:** wirkt nur nach vorn. Gespeicherte Einträge, auch automatische, bleiben; neue
  Stufen rechnen mit der neuen Regel ab dem Ausgangseintrag, nur an Terminen nach `preissteigerungBetrachtetBis`.
  Dasselbe gilt, wenn `naechsteAm`, der Beginn oder `preisgarantieBis` nachträglich geändert werden: Termine, die schon
  betrachtet waren (auch solche, die damals in der Garantie lagen), entstehen nicht nachträglich.
- **Seit dem letzten Speichern fällig:** Eine Stufe, die erst nach dem Speichern fällig wird (oder bei Verträgen,
  die vor 0.2.2 gespeichert wurden), legt erst das nächste Speichern an. Bis dahin rechnet das Backend sie beim
  Lesen ein: `betrag`, `kostenProMonat`, `kostenImJahr` und `eigenerAnteil` rechnen mit ihr, `betragErrechnet` ist
  `true`, in `berechnet.preiszeilen` steht sie mit `errechnet: true` und ist dort `AKTUELL`, im `preisverlauf` steht
  sie als `ERRECHNET`. In `preise` steht sie nicht (dort nur Gespeichertes, die SPA schickt `preise` beim Ändern
  zurück); `AKTUELL` ist dann der gespeicherte Eintrag, auf dem sie aufbaut.

| Feld | Pflicht | Werte und Regeln |
|---|---|---|
| `art` | ja | `PROZENT` oder `BETRAG` |
| `prozent` | bei `PROZENT` | Dezimal-String größer 0, höchstens 100, höchstens zwei Nachkommastellen (z.&nbsp;B. `"2.75"`); die Antwort liefert zwei (`"2.50"`) |
| `betrag` | bei `BETRAG` | Dezimal-String größer 0, höchstens 2 Nachkommastellen, in der Währung des Vertrags |
| `rhythmus` | ja | `VIERTELJAEHRLICH`, `HALBJAEHRLICH`, `JAEHRLICH`, `ZWEIJAEHRLICH`, `DREIJAEHRLICH` |
| `naechsteAm` | ja | Datum der nächsten (bzw. ersten) Erhöhung; Anker im Rhythmus wie `beginn` für die Abbuchungen, darf in der Vergangenheit liegen. Die [Vorschau](#vorschau) schlägt `beginn` plus einen Rhythmus vor (`vorschlagNaechsteAm`) |

| Regel | Feldfehler (an `preissteigerung.…`) |
|---|---|
| `art`, `rhythmus`, `naechsteAm` angegeben | `NotNull` |
| zur `art` genau der passende Wert (`prozent` bzw. `betrag`), der andere leer | `PassenderWert` an `prozent` bzw. `betrag` |
| `prozent` Dezimal-String größer 0, höchstens 100, zwei Nachkommastellen | `Dezimalzahl`, `DecimalMin`, `DecimalMax`, `Digits` an `prozent` |
| `betrag` Dezimal-String größer 0, höchstens 2 Nachkommastellen | `Dezimalzahl`, `Positive`, `Digits` an `betrag` |
| `betrag` mit höchstens so vielen Nachkommastellen wie die `waehrung` | `Nachkommastellen` an `betrag`, `parameter.stellen` |

Dazu `PlausiblesDatum` an `naechsteAm` und an `preisgarantieBis`. Jede Stufe, ob gespeichert oder prognostiziert, wird
kaufmännisch auf die Nachkommastellen der Währung gerundet (in `ISK` auf ganze Kronen), die nächste rechnet mit der
gerundeten weiter.

## Antwort

Die Antwort enthält die gespeicherten Felder wie oben, die Kategorie als Objekt `{ id, schluessel, name, farbe }` (wie
bei den [Kategorien](#kategorien)) statt `kategorieId`, dazu `id` und `version` sowie `betrag`, den aktuellen Preis (siehe
[Preise](#preise)) mit `betragErrechnet` (`true`, wenn er eine seit dem letzten Speichern fällige Stufe ist, siehe
[Fällige Stufen](#faellige-stufen); die SPA zeigt dann „errechnet“). Beide sind berechnet und gehören nicht in die
Anfrage, ebenso `preissteigerungBetrachtetBis` (Datum oder `null`, siehe
[Gelöschte Stufen bleiben gelöscht](#betrachtet-bis)); den schickt die SPA nur an die [Vorschau](#vorschau).
`unterbrechungen` (`[{ id, von, bis, art }]`, von `von` bis einschließlich `bis` wurde nichts abgebucht, sortiert nach
`von`, siehe [Wieder aufnehmen](#wieder-aufnehmen)) ist
gespeichert, wird beim Ändern aber nicht als Liste zurückgeschickt, sondern über `unterbrechungIds`.
Was das Backend sonst berechnet, steht in `berechnet`; das hängt vom heutigen Tag ab und wird beim Ändern
nicht zurückgeschickt. Alle Beträge, auch die berechneten, sind Dezimal-Strings in `waehrung`, mit genau deren
Nachkommastellen (`"586.80"` in EUR, `"58680"` in ISK):

```json
"waehrung": "EUR",
"betrag": "586.80",
"betragErrechnet": false,
"preise": [
  { "gueltigAb": "2023-01-01", "betrag": "549.00", "art": "FRUEHER", "automatisch": false },
  { "gueltigAb": "2026-01-01", "betrag": "586.80", "art": "AKTUELL", "automatisch": false }
],
"berechnet": {
  "status": "AKTIV",
  "kostenProMonat": "48.90",
  "kostenImJahr": "586.80",
  "kostenImJahrMitPrognose": false,
  "jahr": 2026,
  "eigenerAnteil": null,
  "einmalkosten": "49.00",
  "vertragsende": null,
  "aktuellerBeginn": "2023-01-01",
  "wiederaufnahme": null,
  "naechstePreisaenderung": { "ab": "2027-01-01", "betrag": "601.47", "art": "PROGNOSE" },
  "preiszeilen": [
    { "ab": "2023-01-01", "betrag": "549.00", "art": "FRUEHER", "automatisch": false, "errechnet": false },
    { "ab": "2026-01-01", "betrag": "586.80", "art": "AKTUELL", "automatisch": false, "errechnet": false }
  ],
  "prognose": [
    { "ab": "2027-01-01", "betrag": "601.47" },
    { "ab": "2028-01-01", "betrag": "616.51" },
    { "ab": "2029-01-01", "betrag": "631.92" }
  ],
  "preisverlauf": [
    { "ab": "2023-01-01", "betrag": "549.00", "art": "GEZAHLT" },
    { "ab": "2026-01-01", "betrag": "586.80", "art": "GEZAHLT" },
    { "ab": "2027-01-01", "betrag": "601.47", "art": "PROGNOSE" },
    …
  ],
  "kuendigung": { "art": "KUENDIGEN_BIS", "kuendigenBis": "2026-11-30", "zum": "2026-12-31", "fristMonate": 1, "dringend": true }
}
```

- **Status**, die erste passende Zeile:

  | Bedingung | `status` |
  |---|---|
  | `gekuendigtZum` vor `beginn` (läuft nie; gekündigt zum Beginn läuft er einen Tag) | `STORNIERT` |
  | `beginn` nach heute, auch wenn schon gekündigt | `NICHT_BEGONNEN` |
  | heute liegt in einer [Unterbrechung](#wieder-aufnehmen) (Wiederaufnahme in der Zukunft) | `UNTERBROCHEN` |
  | `gekuendigtZum` vorbei, oder kündbar mit Verlängerung `KEINE` und Laufzeitende vorbei | `BEENDET` |
  | `gekuendigtZum` kommt noch | `GEKUENDIGT` |
  | sonst | `AKTIV` |
- **`vertragsende`:** der letzte Vertragstag: `gekuendigtZum` oder das Laufzeitende eines kündbaren Vertrags mit
  Verlängerung `KEINE`, bei beiden Daten das frühere; `null` bei offenem Ende (auch bei einem Laufzeitende mit
  Verlängerung). Die SPA zeigt damit „Beginn – Ende“ bei beendeten Verträgen. Abbuchungen, Prognose und Preise nach
  diesem Tag zählen nicht.
- **`aktuellerBeginn`:** der Beginn der letzten Phase: nach einer [Unterbrechung](#wieder-aufnehmen) der Tag der
  Wiederaufnahme (`bis` + 1 der letzten), sonst `beginn`. Ab ihm zählen Laufzeit und Verlängerung; die SPA zeigt
  damit „wieder seit …“.
- **`wiederaufnahme`:** `{ fruehestens, vorschlag }`, wenn sich der Vertrag [wieder aufnehmen](#wieder-aufnehmen)
  lässt (Status `GEKUENDIGT` oder `BEENDET` mit `vertragsende`), sonst `null`. `fruehestens` ist `vertragsende` + 1,
  `vorschlag` `fruehestens` oder heute, was später liegt (Vorbelegung im Dialog).
- **`kostenProMonat`:** `betrag` ÷ Monate der Zahlweise (gerundet nach
  [ADR 0011](../entscheidungen/0011-rundung-von-geldbetraegen.md)); umgerechnet, nicht abgebucht.
- **`kostenImJahr`:** Summe aller Abbuchungen im Kalenderjahr `jahr` (dem laufenden Jahr laut Backend; die SPA
  beschriftet damit „Kosten <Jahr>“ statt mit der Uhr des Browsers), jede mit dem Preis, der an ihrem Tag gilt.
  Abgebucht wird ab `beginn` im Takt der Zahlweise (1, 3, 6 oder 12 Monate), immer vom Beginn aus gezählt (Beginn
  31.01. monatlich: 28.02., 31.03.), auch schon erfolgte Abbuchungen und die eines noch nicht begonnenen Vertrags,
  nicht nach `vertragsende` (eine Abbuchung genau an diesem Tag zählt noch; ein stornierter Vertrag hat keine).
  In einer [Unterbrechung](#wieder-aufnehmen) wird nichts abgebucht; danach beginnt der Takt neu am Tag der
  Wiederaufnahme (Beginn 15.01. monatlich, unterbrochen 01.06.–31.08.: bis 15.05., dann 01.09., 01.10. …).
  Ohne Abbuchungen im Jahr 0. Eine Abbuchung nach einer errechneten Stufe rechnet mit ihr; ab einem Termin der
  [Prognose](#prognose) mit dem prognostizierten Preis, dafür zählen alle Termine im Jahr, nicht nur die drei aus
  `prognose`.
- **`kostenImJahrMitPrognose`:** `true`, wenn eine Abbuchung in `kostenImJahr` mit einem nicht gespeicherten Preis
  rechnet, einem prognostizierten oder einem [errechneten](#faellige-stufen); die SPA zeigt dann „inkl. Prognose“.
  Gespeicherte automatische Preise zählen nicht dazu.
- **`eigenerAnteil`:** `{ betrag, kostenProMonat, kostenImJahr }`, der eigene Anteil an `betrag` (je Abbuchung,
  für „Dein Anteil: 50&nbsp;% von 586,80&nbsp;€ = 293,40&nbsp;€ jährlich“), `kostenProMonat` und `kostenImJahr` bei
  einem `anteilProzent` unter 100; sonst `null` (dann sind die vollen Kosten der eigene Anteil). Der Anteil wird
  jeweils auf den ungerundeten Wert angewendet und erst dann gerundet
  ([ADR 0011](../entscheidungen/0011-rundung-von-geldbetraegen.md)): 13,99&nbsp;€ monatlich zu 33,3&nbsp;% sind
  4,66&nbsp;€ je Abbuchung und im Monat und 55,90&nbsp;€ im Jahr. Weil jeder Wert für sich gerundet wird, ergibt
  `eigenerAnteil.betrag` umgerechnet nicht zwingend cent-genau `eigenerAnteil.kostenProMonat`. `betrag` und
  `naechstePreisaenderung` bleiben die vollen Beträge, denn so viel wird abgebucht.
- **`einmalkosten`:** Summe aller [Einmalkosten](#einmalkosten) des Vertrags, unabhängig vom Jahr und mit dem vollen
  Betrag (ohne Anteil; die Details zeigen sie als „Gesamt“). Ohne Einträge 0.
- **`naechstePreisaenderung`:** `{ ab, betrag, art }`, der Eintrag der Preisliste nach dem heute gültigen, `art`
  `ANGEKUENDIGT`. Beginnt der Vertrag erst in der Zukunft, ist der erste Eintrag keine Änderung (er ist schon
  `betrag`). Sonst der erste Preis der [Prognose](#prognose) mit `art` `PROGNOSE`; ein angekündigter Eintrag kommt
  immer zuerst, weil die Prognose erst danach beginnt. Eine errechnete Stufe ist keine Änderung, sie ist schon
  `betrag`. `null`, wenn keine bekannt ist oder der Vertrag beendet, storniert oder unterbrochen ist.
- <a id="preiszeilen"></a>**`preiszeilen`:** die Preise für die Anzeige (Tab „Preisverlauf“ der Details)
  `{ ab, betrag, art, automatisch, errechnet }`, fertig sortiert: die gespeicherten Einträge aus `preise` und die
  seit dem letzten Speichern fälligen Stufen (`errechnet: true`, siehe [Fällige Stufen](#faellige-stufen)), nach `ab`.
  `art` wie in [Preise](#preise) (`FRUEHER`, `AKTUELL`, `ANGEKUENDIGT`), aber genau der Eintrag von `betrag` ist
  `AKTUELL`, auch eine errechnete Stufe; der gespeicherte, auf dem sie aufbaut, ist dann `FRUEHER`. `automatisch` wie
  in `preise`, bei errechneten `false` (gespeichert sind sie noch nicht). Eine errechnete Stufe liegt immer nach dem
  letzten gespeicherten Eintrag bis heute und höchstens heute, nie am Tag eines gespeicherten; fiele sie doch auf
  einen, stünde der gespeicherte zuerst. Ohne errechnete Stufe sind es die Einträge von `preise`. Die
  [Prognose](#prognose) steht nicht darin. Die SPA zeigt die Liste, wie sie kommt; zum Bearbeiten nimmt sie `preise`.
- <a id="prognose"></a>**`prognose`:** die nächsten drei Preise `{ ab, betrag }` aus der
  [Preissteigerung](#preissteigerung) nach heute; leer ohne Regel oder bei einem beendeten, stornierten oder
  unterbrochenen Vertrag.
  Sie setzt beim letzten Eintrag der Preisliste an, samt den [errechneten Stufen](#faellige-stufen) bis heute
  (ein Termin heute ist schon fällig, nicht Prognose). Übersprungen werden Termine bis einschließlich des
  `gueltigAb` dieses Eintrags, bis einschließlich `preisgarantieBis` und nach dem Vertragsende; Termine und Rundung
  wie unter [Preissteigerung](#preissteigerung). Trägt der Nutzer den echten neuen Preis ein, rechnet die Prognose von
  dort weiter. `betrag` und `kostenProMonat` rechnen nicht mit der Prognose.
- **`preisverlauf`:** die Punkte für das Diagramm `{ ab, betrag, art }`, sortiert nach `ab`: die Einträge von
  [`preiszeilen`](#preiszeilen) (gespeicherte `FRUEHER` und `AKTUELL` als `GEZAHLT`, auch automatische;
  `ANGEKUENDIGT` als `ANGEKUENDIGT`; errechnete als `ERRECHNET`) und danach die drei aus `prognose` (`PROGNOSE`).
  Liste und Diagramm zeigen so denselben Stand. Die SPA zeichnet nur.
- **Kündigung:** `art` ist die erste passende Zeile:

  | Bedingung | `art` | Daten |
  |---|---|---|
  | Status `BEENDET` | `BEENDET` | keine |
  | Status `STORNIERT` | `STORNIERT` | keine |
  | Status `UNTERBROCHEN` | `WIEDER_AB` | `zum` = Tag der Wiederaufnahme |
  | Status `GEKUENDIGT`, oder `NICHT_BEGONNEN` und schon gekündigt | `GEKUENDIGT` | `zum` = `gekuendigtZum` |
  | nicht kündbar | `NICHT_KUENDBAR` | keine |
  | Verlängerung `KEINE` mit Laufzeitende | `ENDET` | `zum` = Laufzeitende |
  | kein Vertragsende bestimmbar | `KEINE_LAUFZEIT` | keine |
  | Laufzeitende vorbei oder leer, Verlängerung um einen Monat (`MONATLICH` oder `ZAHLUNGSINTERVALL` bei monatlicher Zahlweise) | `MONATLICH_KUENDBAR` | `kuendigenBis`, `zum`; nie `dringend` |
  | sonst | `KUENDIGEN_BIS` | `kuendigenBis`, `zum`; `dringend` bei höchstens 45 Tagen bis `kuendigenBis` |

  Ein noch nicht begonnener Vertrag wird wie ein laufender berechnet (er lässt sich schon kündigen).
  - **Vertragsende** (für `zum`): mit Laufzeitende dieses, so oft um die Verlängerung (Zahlungsintervall, 1 oder
    12 Monate) verlängert, bis `kuendigenBis` nicht in der Vergangenheit liegt; gezählt vom Laufzeitende aus, ein
    Monatsende bleibt eins. Ohne Laufzeitende endet die erste Laufzeit eine Verlängerung nach `aktuellerBeginn`
    (ohne Unterbrechung `beginn`)
    (`ZAHLUNGSINTERVALL` ein Zahlungsintervall, `MONATLICH` ein Monat, `ZWOELF_MONATE` zwölf Monate), jede weitere
    entsprechend später, immer **vom Beginn aus** gezählt: Ende ist der Tag vor dem Beginn-Tag im jeweiligen Monat;
    gibt es den Tag dort nicht, der Monatsletzte (§ 188 Abs. 3 BGB). Beginn 15.03. monatlich → 14.04., 14.05.;
    Beginn 31.01. → 28.02., 30.03., 30.04. Ohne `verlaengerung` gilt nur das Laufzeitende selbst.
  - **`kuendigenBis`** = Vertragsende minus Frist. Endet der Vertrag am Monatsende, ist auch
    `kuendigenBis` ein Monatsende (30.11. mit einem Monat Frist → 31.10.).
  - **`KEINE_LAUFZEIT`** gibt es auch bei einem Laufzeitende ohne Angabe zur Verlängerung, sobald
    `kuendigenBis` vorbei ist; vorher ist es `KUENDIGEN_BIS`. Die SPA zeigt dafür „Kein Kündigungstermin
    bestimmbar“.
  - `fristMonate` ist die hinterlegte Frist (`null`, wenn keine angegeben ist; gerechnet wird dann mit 0).

Fehler: **400** `VALIDIERUNG` mit den Feldfehlern aus der Tabelle (und den üblichen wie `NotNull`,
`Size`, `Max`, `DecimalMin`, `DecimalMax`, `Digits`).

## Verträge auflisten

`GET /api/vertraege` → **200** mit allen Verträgen des Haushalts, je Vertrag wie in der
[Antwort](#antwort) oben (die Details brauchen also keinen eigenen Aufruf). Ohne Verträge `[]`, kein
Paging. Sortiert nach Dringlichkeit der Kündigung (`berechnet.kuendigung.art`):

| Rang | `art` | innerhalb nach |
|---|---|---|
| 1 | `KUENDIGEN_BIS` und `ENDET` gemeinsam | `kuendigenBis` bzw. `zum` |
| 2 | `MONATLICH_KUENDBAR` | `kuendigenBis` |
| 3 | `KEINE_LAUFZEIT` | – |
| 4 | `NICHT_KUENDBAR` | – |
| 5 | `GEKUENDIGT` | `zum` |
| 6 | `WIEDER_AB` (unterbrochen) | `zum` |
| 7 | `BEENDET` und `STORNIERT` | – |

Ein Vertrag, der in sechs Wochen ohne Kündigung endet, steht also vor einer Kündigungsfrist in zehn
Monaten. Bei gleichem Rang und Datum entscheidet der angezeigte Name (`bezeichnung`, sonst `anbieter`;
ohne Groß-/Kleinschreibung und Akzente), zuletzt die `id`.

## Vertrag abrufen

`GET /api/vertraege/{id}` → **200** mit dem Vertrag wie in der [Antwort](#antwort) oben, inkl. `version`
für das Ändern und `berechnet` zum heutigen Tag. Unbekannte ID oder Vertrag eines anderen Haushalts →
**404** `NICHT_GEFUNDEN`; ID nicht im UUID-Format → **400** `ANFRAGE_UNGUELTIG`.

## Vertrag ändern

`PUT /api/vertraege/{id}` (CSRF-Token nötig) mit allen Feldern wie beim [Anlegen](#vertrag-anlegen)
plus `version` aus der Antwort (Schema `VertragAenderung`) → **200** mit dem Vertrag wie in der
[Antwort](#antwort), inkl. der neuen `version`:

```json
{ "version": 2, "anbieter": "Musterversicherung AG", "kategorieId": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b", … }
```

Alle Felder werden ersetzt, `preise` und `einmalkosten` als ganze Liste (Konflikte deckt die `version` des Vertrags
ab). Bei `kuendbar: false` gilt dasselbe Leeren wie beim Anlegen.

**Andere `waehrung`:** Die Beträge werden nicht umgerechnet, sondern nur an die Nachkommastellen der neuen Währung
angepasst, kaufmännisch gerundet: Preise (auch automatische Stufen, die automatisch bleiben und nicht neu berechnet
werden), Einmalkosten und der Betrag der Preissteigerung. Aus 12,50 EUR werden 13 ISK; die Antwort zeigt die
angepassten Beträge ([ADR 0033](../entscheidungen/0033-summen-in-der-haushaltswaehrung.md)). Bleibt die Währung, lehnt
`Nachkommastellen` zu viele Stellen ab.

**Unterbrechungen entfernen:** `unterbrechungIds` (Pflicht, darf leer sein) sind die IDs der
[Unterbrechungen](#wieder-aufnehmen), die bleiben sollen; fehlende werden gelöscht, in derselben Transaktion und mit
derselben `version`. Der Vertrag zählt dort dann als durchgehend gelaufen, die beiden Phasen werden eine, mit
Abbuchungen. Anlegen oder ändern lassen sie sich so nicht, das geht nur über die Wiederaufnahme. Eine Wiederaufnahme
ganz zurücknehmen heißt: Unterbrechung entfernen und `gekuendigtZum` setzen; ein Datum korrigieren: entfernen,
Kündigung setzen, erneut wieder aufnehmen. Zu den verbleibenden Unterbrechungen müssen die Angaben passen:

| Regel | Feld | Wann |
|---|---|---|
| `Unbekannt` | `unterbrechungIds[i]` | der Vertrag hat keine Unterbrechung mit dieser ID |
| `BeginnVorUnterbrechung` | `beginn` | `beginn` liegt nicht vor der ersten Unterbrechung; `parameter.von` ist ihr erster Tag |
| `KuendigungNachUnterbrechung` | `gekuendigtZum` | vor `aktuellerBeginn` (die letzte Phase dauert mindestens einen Tag); `parameter.wiederAb` = `aktuellerBeginn` |
| `LaufzeitendeNachAktuellemBeginn` | `laufzeitende` | vor `aktuellerBeginn`; `parameter.wiederAb` = `aktuellerBeginn` |

Bis auf `Unbekannt` sind das [Regeln über mehrere Felder](#vertragsregeln) und kommen mit den übrigen auf einmal.

Fehler: **400** `VALIDIERUNG` wie beim Anlegen, zusätzlich `version` und `unterbrechungIds` (`NotNull`); veraltete
`version` → **409** `KONFLIKT`; unbekannte ID oder Vertrag eines anderen Haushalts → **404**
`NICHT_GEFUNDEN`; ID nicht im UUID-Format → **400** `ANFRAGE_UNGUELTIG`.

## Vertrag löschen

`DELETE /api/vertraege/{id}?version=3` (CSRF-Token nötig) → **204** ohne Body. Endgültig, ohne
Papierkorb; wer einen Vertrag behalten, aber nicht mehr zählen will, setzt „Gekündigt“ mit einem
vergangenen Datum (`gekuendigtZum`, Status dann `BEENDET`).

Fehler: veraltete `version` → **409** `KONFLIKT` (der Vertrag bleibt); `version` fehlt oder ist keine
Zahl, ID nicht im UUID-Format → **400** `ANFRAGE_UNGUELTIG`; unbekannte ID oder Vertrag eines anderen
Haushalts → **404** `NICHT_GEFUNDEN`, auch beim zweiten Löschen derselben ID (die SPA kann das als
„schon weg“ behandeln und neu laden).

## Wieder aufnehmen

Ein gekündigter oder beendeter Vertrag lässt sich wieder aufnehmen, z.&nbsp;B. ein Streaming-Abo, das über den Sommer
gekündigt war ([ADR 0023](../entscheidungen/0023-unterbrechungen-statt-pausen-status.md)). Statt eines neuen Vertrags
bleibt es derselbe; die Zeit dazwischen ist eine **Unterbrechung**: Darin wird nichts abgebucht, Preise und
Erhöhungen gelten nach Kalender weiter (wer nach einer Preiserhöhung wieder einsteigt, zahlt den neuen Preis).

`POST /api/vertraege/{id}/wiederaufnahme` (CSRF-Token nötig, Schema `VertragWiederaufnahme`) → **200** mit dem
Vertrag wie in der [Antwort](#antwort) (es entsteht kein neuer Vertrag, daher kein 201):

```json
{ "version": 3, "datum": "2026-09-01", "laufzeitende": null, "verlaengerung": "ZAHLUNGSINTERVALL",
  "kuendigungsfristMonate": 0, "betrag": "13.99" }
```

| Feld | Pflicht | Bedeutung |
|---|---|---|
| `version` | ja | wie beim [Ändern](#vertrag-ändern) |
| `datum` | ja | erster Tag nach der Unterbrechung; Vorbelegung `berechnet.wiederaufnahme.vorschlag` |
| `laufzeitende` | nein | neue Mindestlaufzeit, wie beim Ändern auch bei nicht kündbaren Verträgen gespeichert |
| `verlaengerung` | bei kündbaren | wie beim Anlegen; bei `kuendbar: false` ignoriert |
| `kuendigungsfristMonate` | nein | 0–24; bei `kuendbar: false` ignoriert |
| `betrag` | nein | neuer Preis ab `datum` in der Währung des Vertrags als Dezimal-String, nur wenn er sich ändert (`Dezimalzahl`, `Positive`, `Digits`; zu viele Nachkommastellen für die Währung: `Nachkommastellen` an `betrag`) |

**Wirkung:**
- Liegt zwischen `vertragsende` + 1 und `datum` − 1 mindestens ein Tag, wird das eine Unterbrechung
  `{ id, von, bis, art: "KUENDIGUNG" }`. Mit `datum` = `berechnet.wiederaufnahme.fruehestens` entsteht keine: Der
  Vertrag läuft nahtlos im alten Takt weiter, `aktuellerBeginn` bleibt `beginn`.
- `gekuendigtZum` wird geleert, `laufzeitende`, `verlaengerung` und `kuendigungsfristMonate` werden übernommen; sie
  zählen ab `aktuellerBeginn`.
- `betrag` wird ein eingetragener Preis ab `datum`. Ein automatischer Preis an diesem Tag
  ([ADR 0022](../entscheidungen/0022-automatische-preiserhoehungen-speichern.md), in diesem Speichern fällig; gespeichert
  nur in Altdaten, weil kein Preis nach dem Vertragsende liegt) wird ersetzt und entsteht nicht wieder ([Gelöschte Stufen bleiben gelöscht](#betrachtet-bis)).
- [Fällige Stufen](#faellige-stufen) werden gespeichert wie beim Ändern, auch die in der Unterbrechung.
- Liegt `datum` in der Zukunft, ist der Vertrag bis dahin `UNTERBROCHEN` (Kündigung `WIEDER_AB`) und zählt wie ein
  beendeter nicht in „Laufende Verträge“ und „Kosten pro Monat“.

**Fehler:**
- **409** `WIEDERAUFNAHME_NICHT_MOEGLICH`: Status nicht `GEKUENDIGT` oder `BEENDET` oder kein `vertragsende`,
  z.&nbsp;B. `AKTIV`, `STORNIERT` oder `UNTERBROCHEN` (also genau, wenn `berechnet.wiederaufnahme` `null` ist).
- **409** `KONFLIKT`: veraltete `version`.
- **400** `VALIDIERUNG`, `version` und `datum` `NotNull`, `PlausiblesDatum`, `Max` usw. wie üblich, außerdem:

  | Regel | Feld | Wann |
  |---|---|---|
  | `NachVertragsende` | `datum` | `datum` ≤ `vertragsende`; `parameter.vertragsende` für den Text |
  | `NotNull` | `verlaengerung` | fehlt bei einem kündbaren Vertrag |
  | `LaufzeitendeBeiEnde` | `verlaengerung` | `KEINE` ohne `laufzeitende` |
  | `LaufzeitendeNachBeginn` | `laufzeitende` | vor `datum`; wie am Vertrag mit `parameter.beginn` (hier = `datum`) |

  Diese Vorbedingungen prüft das Backend nacheinander und meldet den ersten Verstoß. Danach die
  [Regeln über mehrere Felder](#vertragsregeln) am wieder aufgenommenen Vertrag, alle auf einmal:

  | Regel | Feld | Wann |
  |---|---|---|
  | `GueltigAbEindeutig` | `betrag` | an `datum` gibt es schon einen eingetragenen Preis (nur in Altdaten, siehe `PreisNichtNachVertragsende` unter [Preise](#preise)) |
  | jede andere | `null` | gespeicherte Angaben verletzen sie (Altdaten); korrigieren lässt sich das über [Ändern](#vertrag-ändern) |
- **404** `NICHT_GEFUNDEN`: unbekannte ID oder Vertrag eines anderen Haushalts.

## Übersicht der Verträge

`GET /api/vertraege/uebersicht` → **200** mit den Kennzahlen für die Kachel auf der Startseite und den
Kopf der Seite „Verträge“, zum heutigen Tag berechnet:

```json
{
  "laufendeVertraege": 9,
  "kostenProMonat": { "wert": "202.08", "waehrung": "EUR" },
  "kostenImJahr": { "wert": "2398.43", "waehrung": "EUR" },
  "kostenImJahrMitPrognose": true,
  "einmalkostenImJahr": { "wert": "149.00", "waehrung": "EUR" },
  "umgerechnet": true,
  "unvollstaendig": false,
  "kursVom": "2026-11-27",
  "jahr": 2026,
  "hatAnteile": true,
  "hatNichtBegonnene": false,
  "naechsteKuendigungsfristen": [
    { "id": "…", "anbieter": "Musterversicherung AG", "bezeichnung": "Kfz-Versicherung",
      "betrag": { "wert": "586.80", "waehrung": "EUR" }, "zahlweise": "JAEHRLICH",
      "kuendigenBis": "2026-11-30", "zum": "2026-12-31", "dringend": true }
  ]
}
```

- **Laufend** sind die Verträge mit `berechnet.status` `AKTIV` oder `GEKUENDIGT` (Stand heute): gekündigte zählen
  bis zu ihrem Ende mit, noch nicht begonnene erst ab ihrem Beginn (ein Vertrag ab 01.12. ab dem 01.12.),
  beendete, unterbrochene und stornierte nicht.
- **Kosten:** je ein Betrag mit Wert und Währung (außerhalb eines Vertrags, siehe
  [Geldbeträge](../api.md#geldbeträge-und-datum)), immer in der Währung des Haushalts, nie `null` (ohne passende
  Verträge `0`). Verträge in einer anderen Währung rechnet das Backend mit den Referenzkursen der EZB um, ungerundet je
  Vertrag; gerundet wird erst die Summe, auf die Nachkommastellen der Haushaltswährung
  ([ADR 0033](../entscheidungen/0033-summen-in-der-haushaltswaehrung.md)). Welcher Kurs gilt, steht bei der einzelnen
  Summe; gibt es an einem Tag keinen (Wochenende, Feiertag), gilt der letzte davor, für künftige Tage der neueste.
  Geteilte Verträge zählen nur mit ihrem `anteilProzent`; der Anteil wird je Vertrag ungerundet angewendet und erst
  die Summe gerundet, die Summe der `berechnet.eigenerAnteil` aus der Liste kann daher um einige Cent abweichen.
  - `kostenProMonat`: über die laufenden Verträge aus den heute gültigen Beträgen, auf den Monat umgelegt, nicht
    abgebucht; in eine andere Währung mit dem neuesten Kurs. Summiert werden die exakten Jahreswerte (Betrag × 12 ÷
    Monate der Zahlweise), der Monatswert ist Summe ÷ 12, erst dann gerundet. Die Summe der `kostenProMonat` aus der Liste kann daher um einige Cent
    abweichen ([ADR 0011](../entscheidungen/0011-rundung-von-geldbetraegen.md)).
  - `kostenImJahr`: Summe von `berechnet.kostenImJahr` über die laufenden Verträge **und** die im Jahr
    beendeten oder noch nicht begonnenen mit Abbuchungen im Jahr; `jahr` wie dort. Sie passt also nicht zwingend zu
    `laufendeVertraege` und ist auch nicht `kostenProMonat` × 12 (Preisänderungen im Jahr, Rundung, Kurse). Ohne
    Einmalkosten, mit der Prognose wie am Vertrag. In eine andere Währung wird jede Abbuchung mit dem Kurs ihres Tages
    umgerechnet, künftige mit dem neuesten.
  - `kostenImJahrMitPrognose`: `true`, wenn ein Vertrag mit `berechnet.kostenImJahrMitPrognose` in `kostenImJahr`
    eingeht („inkl. Prognose“).
  - `einmalkostenImJahr`: Summe der im Kalenderjahr `jahr` fälligen [Einmalkosten](#einmalkosten) über **alle**
    Verträge, auch beendete, noch nicht begonnene und stornierte (eine Gebühr im März zählt, auch wenn der Vertrag im
    Juni endet); `0` ohne solche Einträge. In eine andere Währung jeder Eintrag mit dem Kurs seiner Fälligkeit,
    künftige mit dem neuesten.
- **`umgerechnet`:** `true`, wenn eine der drei Summen einen Betrag aus einer anderen Währung enthält; die SPA weist
  dann auf die Umrechnung hin, mit **`kursVom`**, dem Tag des neuesten verwendeten Kurses (`null` ohne Umrechnung).
- **`unvollstaendig`:** `true`, wenn für einen Vertrag kein Kurs da war (EZB nicht erreichbar und nichts im Cache).
  Er fehlt dann ganz in der betroffenen Summe, die übrigen zählen; die SPA zeigt „Nicht alle Werte konnten aufgrund
  technischer Probleme berücksichtigt werden.“ Beide Kennzeichen gelten für alle drei Summen zusammen.
- **`naechsteKuendigungsfristen`:** die vier ersten Verträge mit `art` `KUENDIGEN_BIS` (auch noch nicht begonnene) in der
  Reihenfolge der [Liste](#verträge-auflisten), nur mit den Angaben für die Kachel (`betrag` = aktueller
  Preis mit der Währung des Vertrags, auch bei geteilten Verträgen voll); `kuendigenBis`,
  `zum` und `dringend` wie in `berechnet.kuendigung`. Endende und monatlich kündbare Verträge stehen
  nicht darin.
- **`hatAnteile`:** `true`, wenn ein Vertrag, der in `kostenProMonat`, `kostenImJahr` oder `einmalkostenImJahr`
  eingeht, ein `anteilProzent` unter 100 hat; die SPA zeigt dann „Bei geteilten Verträgen nur dein Anteil“.
- **`hatNichtBegonnene`:** `true`, wenn ein Vertrag wegen eines späteren Beginns (`NICHT_BEGONNEN`) nicht in
  `kostenProMonat` zählt; die SPA zeigt dann „Ohne Verträge, die erst später beginnen“.
- Ohne laufende Verträge, im Jahr beendete und Einmalkosten im Jahr: `laufendeVertraege` 0, alle Summen `0` in der
  Haushaltswährung, `umgerechnet`, `unvollstaendig`, `hatAnteile` und `hatNichtBegonnene` `false`, `kursVom` `null`.

## Vorschau

`POST /api/vertraege/vorschau` berechnet die Werte für die **Zusammenfassung** und die Statuszeilen des Formulars
„Neuer Vertrag“ bzw. „Vertrag bearbeiten“ („Dein Anteil“, „Prognose“, „Einmalkosten gesamt“), ohne etwas zu
speichern → **200** (ohne `Location`):

```json
{
  "betrag": "13.99",
  "preise": [{ "gueltigAb": "2024-11-22", "betrag": "13.99", "art": "AKTUELL", "automatisch": false, "neu": false }],
  "kostenProMonat": "13.99",
  "eigenerAnteil": { "betrag": "7.00", "kostenProMonat": "7.00" },
  "naechstePreisaenderung": null,
  "prognose": [],
  "einmalkosten": null,
  "kuendigung": { "art": "MONATLICH_KUENDBAR", "kuendigenBis": "2026-11-22", "zum": "2026-11-22", "fristMonate": 0, "dringend": false },
  "vorschlagNaechsteAm": null
}
```

- **Anfrage:** die Formularwerte `waehrung`, `preise`, `zahlweise`, `anteilProzent`, `einmalkosten`,
  `preissteigerung`, `preisgarantieBis`, `preissteigerungBetrachtetBis`, `kuendbar`, `beginn`, `laufzeitende`, `verlaengerung`,
  `kuendigungsfristMonate`, `gekuendigtZum` und `unterbrechungen` wie beim [Anlegen](#vertrag-anlegen); weitere Felder sind
  `ANFRAGE_UNGUELTIG` (siehe [Was die API annimmt](../api.md#was-die-api-annimmt)), die SPA schickt also nur diese. Die Vorschau rechnet nur innerhalb des Vertrags, alle
  Beträge der Antwort sind Dezimal-Strings in `waehrung`, gerundet auf deren Nachkommastellen und mit genau so
  vielen. Ohne `waehrung` rechnet sie in der Währung des Haushalts, mit der die SPA einen neuen Vertrag vorbelegt:
  Sie rundet darauf und prüft `Nachkommastellen` damit
  ([ADR 0037](../entscheidungen/0037-dezimalwerte-als-string.md)).
  `kuendbar` ist Pflicht, alle anderen dürfen fehlen, auch
  `beginn` (ohne Beginn ist der Status `AKTIV`, und ohne Laufzeitende ist kein Vertragsende bestimmbar). Ohne
  `beginn` rechnet die Vorschau ohne Preise, weil der früheste ab dem Beginn gilt und spätere sonst rückwirkend
  gälten. `preissteigerungBetrachtetBis` übernimmt die SPA beim Bearbeiten unverändert aus der Antwort, bei einem
  neuen Vertrag `null`; sonst zeigte die Vorschau gelöschte Stufen wieder als `neu`.
- **`unterbrechungen`:** `[{ von, bis, art }]` (höchstens 100), beim Bearbeiten die verbleibenden aus der Antwort,
  ohne die im Formular zum Entfernen markierten; bei einem neuen Vertrag leer oder weggelassen. Nötig, weil Status
  und Kündigung ab `aktuellerBeginn` zählen. Unvollständige ignoriert die Vorschau. Sie dürfen sich nicht
  überschneiden, zwischen zweien läuft der Vertrag mindestens einen Tag (`UnterbrechungenGetrennt` an
  `unterbrechungen[i].von`); dazu dieselben Regeln wie beim [Ändern](#vertrag-ändern) (`BeginnVorUnterbrechung`,
  `KuendigungNachUnterbrechung`, `LaufzeitendeNachAktuellemBeginn`).
- **Fehlende Werte sind kein Fehler:** Fehlt eine Angabe, ist jeder Wert `null`, der sie braucht (die SPA zeigt
  „Noch offen“); die übrigen werden trotzdem berechnet. **Unvollständige Zeilen** ignoriert die Vorschau: eine
  Preiszeile ohne `gueltigAb` oder `betrag`, Einmalkosten ohne `bezeichnung`, `betrag` oder `faelligAm`, eine Preissteigerung ohne
  `art`, `rhythmus`, `naechsteAm` oder den Wert zur `art` (dann keine Prognose; der Wert der anderen Art zählt
  nicht). Die Regeln über die Liste (`GueltigAbEindeutig`, `PreisNichtVorBeginn`, `ErsterPreisAbBeginn`, dazu
  `Nachkommastellen`, dort zusätzlich an jedem `betrag` der Einmalkosten) gelten für
  die vollständigen Zeilen; `ErsterPreisAbBeginn` also erst mit `beginn` und einer
  vollständigen Zeile.
- **Antwort**, je Wert wie in `berechnet` eines gespeicherten Vertrags ([Antwort](#antwort)); dieselbe Berechnung,
  für dieselben Werte steht nach dem Speichern dasselbe in der Liste:

  | Feld | `null`, wenn |
  |---|---|
  | `betrag` (aktueller Preis) | kein `beginn` oder keine vollständige Preiszeile |
  | `preise` (wie [Preise](#preise) der Antwort, so wie sie nach dem Speichern wären; für die Etiketten der Preisliste im Formular und den Hinweis auf die `neu`-Stufen) | nie; leere Liste ohne `beginn` oder vollständige Preiszeile, unvollständige Zeilen fehlen |
  | `kostenProMonat` | kein Preis oder keine `zahlweise` |
  | `eigenerAnteil` (`{ betrag, kostenProMonat }`; den Anteil am Jahr zeigt das Formular nicht) | kein Preis oder kein Anteil unter 100&nbsp;% |
  | `eigenerAnteil.kostenProMonat` | keine `zahlweise` |
  | `naechstePreisaenderung` | kein Preis oder keine Änderung bekannt |
  | `prognose` | nie; leere Liste ohne oder mit unvollständiger Preissteigerung |
  | `einmalkosten` (Summe) | keine vollständige Zeile |
  | `kuendigung` | nie; ohne Angaben z.&nbsp;B. `KEINE_LAUFZEIT`, bei `kuendbar: false` zählen Verlängerung und Frist wie beim Speichern nicht |

  | `vorschlagNaechsteAm` (Vorschlag für `preissteigerung.naechsteAm`: `beginn` plus einen `rhythmus`, ein Monatsletzter bleibt einer: 31.01. vierteljährlich → 30.04.) | kein `beginn` oder kein `preissteigerung.rhythmus` |

  **Preise wie nach dem Speichern:** Die Vorschau ergänzt die [fälligen Stufen](#faellige-stufen), die das Speichern
  anlegen würde, mit `automatisch: true` und `neu: true` (`neu` gibt es nur in der Vorschau); `betrag` usw. rechnen
  mit ihnen. Die SPA schickt die `neu`-Zeilen beim Speichern nicht mit, das Backend legt sie selbst an. Bei den
  übrigen Zeilen übernimmt die Vorschau `automatisch` aus der Anfrage ungeprüft. Ein `betragErrechnet` gibt es in
  der Vorschau nicht, weil sie den Stand nach dem Speichern zeigt.

  `kostenImJahr`, `preiszeilen`, `preisverlauf` und der Anteil am Jahr stehen nicht in der Vorschau; `preiszeilen`
  braucht sie nicht, weil `preise` dort schon alle Stufen enthält, sortiert und mit genau einem `AKTUELL`. Das Objekt kann später weitere
  Werte bekommen; die SPA liest nur, was sie braucht.
- **Fehler:** Vorhandene Werte prüft die Vorschau wie das Anlegen, nur ohne Pflicht: **400** `VALIDIERUNG` mit
  `felder`, z.&nbsp;B. `Max` bei `kuendigungsfristMonate` oder `Positive` an `preise[i].betrag`, mit gültigen
  Feldern dann die [Regeln über mehrere Felder](#vertragsregeln) wie `LaufzeitendeNachBeginn` oder
  `GueltigAbEindeutig` an `preise[i].gueltigAb` (Positionen wie in der Anfrage; unvollständige Zeilen prüft keine
  Regel). Die Vorschau zeigt also nie Werte, die sich nicht speichern lassen; `PassenderWert` gibt es in
  der Vorschau nicht (eine Regel ohne passenden Wert ist nur unvollständig). Unbekannter Enum-Wert oder kaputtes
  JSON: **400** `ANFRAGE_UNGUELTIG`. Ob ungültige Werte künftig nur die betroffenen Ergebnisse leeren, klärt
  [#79](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/79).
- Die SPA ruft die Vorschau verzögert auf (Debounce), nicht bei jedem Tastendruck; CSRF-Token wie bei allen
  `POST`.
