# Kategorien

Endpunkte des Moduls Kategorien für die SPA. Was für alle Endpunkte gilt (Anmeldung, Fehlerantworten, Feldregeln,
Datenformate, Methoden und `version`), steht in der [API](../api.md).

Der Kategorienkatalog gehört dem Haushalt; Verträge und später Buchungen nutzen denselben
([ADR 0057](../entscheidungen/0057-ein-kategorienkatalog-je-haushalt.md)). Erreichbar ist er mit einer der Komponenten
`VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT`, sonst **403** `KEIN_ZUGRIFF` ([Komponenten](../api.md#komponenten)). Die
Fachbegriffe und ihre Namen in Code, API und Datenbank stehen im [Glossar](../glossar.md#kategorien). Die
Anforderungen (KT-…) stammen aus der [Spec Kategorien und Regeln](https://claude.ai/artifact/WYr71V65Gsi9KawSRRgtDr).

Alle Mitglieder des Haushalts sehen, bearbeiten und löschen den ganzen Katalog (HK-1).

## Fehlercodes

Zusätzlich zu den [allgemeinen Codes](../api.md#fehlerantworten):

| `code`                | Status | Bedeutung                                                                   |
|-----------------------|--------|-----------------------------------------------------------------------------|
| `ZU_VIELE_KATEGORIEN` | 409    | der Haushalt hat schon 100 Kategorien, siehe [Kategorie anlegen](#kategorie-anlegen) |

Die Regeln in `felder` bei `VALIDIERUNG` stehen beim jeweiligen Endpunkt.

## Kategorien abrufen

`GET /api/kategorien` liefert den ganzen Katalog des Haushalts, auch ausgeblendete Kategorien:

```json
[{
  "id": "2b1f5c1e-8a4d-4f0e-9a51-3c6d7e8f9a0b",
  "version": 0,
  "schluessel": "VERSICHERUNG",
  "name": null,
  "art": "AUSGABE",
  "fuerBuchungen": true,
  "fuerVertraege": true,
  "farbe": "TUERKIS",
  "ausgeblendet": false,
  "nutzung": { "buchungen": 0, "vertraege": 2, "regeln": 0, "weitereNichtSichtbare": false }
}]
```

| Feld | Bedeutung |
|---|---|
| `id` | eigene ID im Haushalt; dieselbe Standardkategorie hat in jedem Haushalt eine andere |
| `version` | für das [Ändern](#kategorie-ändern), siehe [`version`](../api.md#fachendpunkte) |
| `schluessel` | bei Standardkategorien der Schlüssel, den die SPA übersetzt, siehe [Standardkategorien](#standardkategorien); sonst `null` |
| `name` | bei eigenen Kategorien der Name, höchstens 100 Zeichen, im Haushalt ohne Groß- und Kleinschreibung nur einmal; sonst `null`. Genau eins von `schluessel` und `name` ist gesetzt |
| `art` | `AUSGABE`, `EINNAHME` oder `UMBUCHUNG` (Geld zwischen eigenen Konten, zählt weder als Einnahme noch als Ausgabe; in der Oberfläche „Zwischen eigenen Konten“) |
| `fuerBuchungen`, `fuerVertraege` | wofür die Kategorie verwendet wird, mindestens eins; für Verträge nur bei `AUSGABE` |
| `farbe` | aus der festen Palette, siehe [Farben](#farben) |
| `ausgeblendet` | `true`: fehlt in der Auswahl neuer Zuordnungen; vorhandene bleiben (KT-6) |
| `nutzung` | wie oft die Kategorie genutzt wird, für die Anzahlen in der Liste (AN-2), die Rückfrage beim Ändern der Art (KT-4) und den Hinweis auf Regeln beim Ausblenden (KT-7). Gezählt wird nur, was der Nutzer sieht (HK-4): `buchungen` in Konten, die er sieht, `vertraege` (alle, die sieht jedes Mitglied), `regeln`, die er sieht. `weitereNichtSichtbare`: es gibt außerdem Buchungen oder Regeln, die er nicht sieht, ohne Anzahl. Buchungen und Regeln zählen erst mit [#417](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/417) und [#419](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/419), bis dahin `0` |

Reihenfolge: nach `art` (`AUSGABE`, `EINNAHME`, `UMBUCHUNG`), darin die Standardkategorien in der Reihenfolge der
Tabelle unten, dann die eigenen nach `name` (ohne Groß- und Kleinschreibung und Akzente). Die SPA sortiert die
übersetzten Namen für die Anzeige selbst.

### Standardkategorien

Jeder Haushalt bekommt beim Einrichten eine eigene Kopie (KT-1), mit diesen Angaben:

| `schluessel` | `art` | Verwendung | `farbe` |
|---|---|---|---|
| `STREAMING_ABOS` | `AUSGABE` | beides | `VIOLETT` |
| `SOFTWARE_APPS` | `AUSGABE` | beides | `BLAU` |
| `VERSICHERUNG` | `AUSGABE` | beides | `TUERKIS` |
| `MOBILFUNK_INTERNET` | `AUSGABE` | beides | `PINK` |
| `MITGLIEDSCHAFTEN` | `AUSGABE` | beides | `ORANGE` |
| `GEBUEHREN_BEITRAEGE` | `AUSGABE` | beides | `GELB` |
| `SONSTIGES` | `AUSGABE` | beides | `GRAU` |
| `LEBENSMITTEL` | `AUSGABE` | Buchungen | `GRUEN` |
| `WOHNEN` | `AUSGABE` | beides | `BRAUN` |
| `MOBILITAET` | `AUSGABE` | beides | `INDIGO` |
| `GESUNDHEIT` | `AUSGABE` | beides | `PINK` |
| `FREIZEIT` | `AUSGABE` | beides | `PFLAUME` |
| `KLEIDUNG` | `AUSGABE` | Buchungen | `OLIV` |
| `GEHALT` | `EINNAHME` | Buchungen | `GRUEN` |
| `UMBUCHUNG` | `UMBUCHUNG` | Buchungen | `GRAU` |

Die Farben legt der Canvas fest: 13 Ausgaben auf 12 Farben, nur `GESUNDHEIT` teilt sich `PINK` mit
`MOBILFUNK_INTERNET`. Bestehende Haushalte hat V33 umgefärbt, wo noch die Farbe aus V32 stand; eine selbst gewählte
Farbe blieb. Eine neue Standardkategorie einer späteren Version bekommen nur neue Haushalte.

### Farben

`GRUEN`, `TUERKIS`, `BLAU`, `VIOLETT`, `PINK`, `ORANGE`, `GELB`, `GRAU`, `OLIV`, `INDIGO`, `PFLAUME`, `BRAUN`
(Schema `Kategoriefarbe`). Die Reihenfolge der Palette legt die SPA fest (nach Farbton: Grün, Oliv, Türkis, Blau,
Indigo, Violett, Pflaume, Pink, Orange, Braun, Gelb, Grau); die des Schemas bedeutet nichts. Beim Anlegen belegt die SPA die erste vor, die in der Art
noch frei ist, sonst `GRAU` (AN-20); das Backend nimmt die Farbe, die sie schickt. Die SPA zeigt die Farbe nur neben
dem Namen, nie allein.

## Kategorie anlegen

`POST /api/kategorien` (CSRF-Token nötig) legt eine eigene Kategorie an, nicht ausgeblendet → **201** mit der
Kategorie wie beim [Abrufen](#kategorien-abrufen) und `Location`:

```json
{ "name": "Haustiere", "art": "AUSGABE", "fuerBuchungen": true, "fuerVertraege": true, "farbe": "BRAUN" }
```

| Feld | Pflicht | Werte und Regeln |
|---|---|---|
| `name` | ja | höchstens 100 Zeichen. Leere Texte werden `null` (siehe [Texte](../api.md#texte)) |
| `art` | ja | `AUSGABE`, `EINNAHME`, `UMBUCHUNG` |
| `fuerBuchungen`, `fuerVertraege` | ja | `true` oder `false` |
| `farbe` | ja | Schema `Kategoriefarbe`, siehe [Farben](#farben) |

Standardkategorien lassen sich nicht anlegen, die Anfrage hat deshalb kein `schluessel`. **Regeln über mehrere
Felder** und Prüfungen gegen den Katalog, alle als Feldfehler bei `VALIDIERUNG`:

| Regel | Feldfehler |
|---|---|
| mindestens eine Verwendung | `MindestensEineVerwendung` an `fuerBuchungen` („Bitte wähle mindestens eine Verwendung.“) |
| für Verträge nur bei der Art `AUSGABE` | `VertraegeNurBeiAusgabe` an `art` |
| der Name ist im Haushalt frei, ohne Groß- und Kleinschreibung, auch gegenüber ausgeblendeten Kategorien und umbenannten Standardkategorien | `NameVergeben` an `name` („Diese Kategorie gibt es schon, vielleicht ist sie ausgeblendet.“) |

Legen zwei gleichzeitig denselben Namen an, bekommt der zweite ebenfalls `NameVergeben`. Die übersetzten Namen der
Standardkategorien kennt nur die SPA; sie vergleicht den Namen zusätzlich mit den angezeigten.

Ein Haushalt hat höchstens 100 Kategorien, Standardkategorien und ausgeblendete mitgezählt. Die 101.:
**409** `ZU_VIELE_KATEGORIEN`. Es gibt keine eigene Reihenfolge, die SPA sortiert nach dem angezeigten Namen.

## Kategorie ändern

`PUT /api/kategorien/{id}` (CSRF-Token nötig) ersetzt alle Angaben, auch bei Standardkategorien → **200** mit der
Kategorie wie beim [Abrufen](#kategorien-abrufen). Felder wie beim [Anlegen](#kategorie-anlegen), dazu:

```json
{ "version": 0, "schluessel": "WOHNEN", "name": null, "art": "AUSGABE", "fuerBuchungen": true,
  "fuerVertraege": true, "farbe": "INDIGO", "ausgeblendet": false }
```

| Feld | Pflicht | Werte und Regeln |
|---|---|---|
| `version` | ja | aus dem [Abrufen](#kategorien-abrufen), siehe [`version`](../api.md#fachendpunkte) |
| `schluessel` | eins von beiden | wie beim Abrufen: Der übersetzte Name der Standardkategorie bleibt. Nur der gespeicherte Schlüssel |
| `name` | eins von beiden | höchstens 100 Zeichen. Bei einer Standardkategorie ersetzt er den Schlüssel endgültig, der Name gilt dann in allen Sprachen (KT-2) |
| `ausgeblendet` | ja | `true` blendet aus, `false` wieder ein (KT-6) |

Die SPA schickt `schluessel` und `name` zurück, wie sie sie bekommen hat, und setzt `name` nur, wenn der Nutzer den
Namen ändert. Sonst würde schon eine neue Farbe in der deutschen Oberfläche den englischen Namen ersetzen.

Name, Art und Farbe wirken sofort überall, auch in vergangenen Monaten (KT-3). Vor dem Ändern der Art fragt die SPA
nach, wenn `nutzung` Buchungen nennt (KT-4); beim Ausblenden nennt sie die Regeln (KT-7). Das Backend lehnt dabei
nichts ab, eine Regel auf eine ausgeblendete Kategorie wirkt weiter.

Zusätzlich zu den Regeln beim Anlegen, alle als Feldfehler bei `VALIDIERUNG`:

| Regel | Feldfehler |
|---|---|
| genau eins von `schluessel` und `name` | `SchluesselOderName` an `name` |
| `schluessel` ist der gespeicherte; eine eigene oder umbenannte Kategorie hat keinen | `SchluesselPasstNicht` an `schluessel` |
| `fuerBuchungen` bleibt, solange Buchungen oder Regeln die Kategorie nutzen, auch solche, die der Nutzer nicht sieht (KT-5) | `VerwendungGebraucht` an `fuerBuchungen` |
| `fuerVertraege` bleibt, solange Verträge die Kategorie nutzen (KT-5); damit bleibt auch die Art `AUSGABE` (`VertraegeNurBeiAusgabe`) | `VerwendungGebraucht` an `fuerVertraege` |

Der eigene Name ist nicht `NameVergeben`. Veraltete `version`: **409** `KONFLIKT`. Unbekannte oder fremde Kategorie:
**404** `NICHT_GEFUNDEN`.

## Kategorie löschen

`DELETE /api/kategorien/{id}?version=3&ersatzId=…` (CSRF-Token nötig) löscht endgültig → **204** ohne Body. Das gilt
für alle Kategorien, auch Standardkategorien und die letzte; ein neuer Vertrag braucht dann zuerst eine neue.

| Parameter | Pflicht | Werte und Regeln |
|---|---|---|
| `version` | ja | aus dem [Abrufen](#kategorien-abrufen), siehe [`version`](../api.md#fachendpunkte) |
| `ersatzId` | bei einer benutzten Kategorie | die Kategorie, zu der alles wechselt, was die gelöschte nutzt |

Eine unbenutzte Kategorie geht ohne Ersatz (KT-8); die Rückfrage stellt die SPA. Nutzen Buchungen, Verträge oder
Regeln sie, auch solche, die der Nutzer nicht sieht (`weitereNichtSichtbare`), ist ein Ersatz Pflicht, sonst
**409** `WIRD_VERWENDET` („Bitte wähle eine Ersatzkategorie, oder blende die Kategorie stattdessen aus.“). Mit Ersatz
wechselt alles in einem Schritt dorthin, auch in Konten, die der Nutzer nicht sieht (KT-9, HK-5); scheitert dabei
etwas, bleibt alles, wie es war. Jedes umgestellte Objekt bekommt eine neue `version`: Ein Formular, das noch die
gelöschte Kategorie zeigt, speichert dann nicht mehr (**409** `KONFLIKT`). Bisher wechseln nur Verträge; Buchungen
und Regeln kommen mit [#417](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/417) und
[#419](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/419).

Ein mitgeschickter Ersatz wird immer geprüft, auch wenn die Kategorie inzwischen unbenutzt ist. Verstöße als
Feldfehler bei `VALIDIERUNG`:

| Regel | Feldfehler |
|---|---|
| der Ersatz gehört zum Haushalt und ist nicht ausgeblendet | `Unbekannt` an `ersatzId` („Diese Kategorie gibt es nicht mehr. Bitte wähle eine andere.“) |
| der Ersatz ist nicht die Kategorie selbst, hat dieselbe `art` und jede Verwendung, die gebraucht wird: `fuerVertraege`, wenn Verträge sie nutzen, `fuerBuchungen`, wenn Buchungen oder Regeln sie nutzen | `ErsatzPasstNicht` an `ersatzId` |

Die SPA bietet als Ersatz nur passende Kategorien an; die Feldfehler kommen vor, wenn sich der Katalog inzwischen
geändert hat. Ordnet jemand die Kategorie gleichzeitig zu, wartet das Löschen und zählt die neue Zuordnung mit;
umgekehrt findet, wer sie während des Löschens zuordnet, sie danach nicht mehr (`Unbekannt` an `kategorieId`).

Veraltete `version`: **409** `KONFLIKT`. `version` fehlt oder ist keine Zahl, `ersatzId` keine UUID: **400**
`ANFRAGE_UNGUELTIG`. Unbekannte oder fremde Kategorie: **404** `NICHT_GEFUNDEN`, auch beim zweiten Löschen.
