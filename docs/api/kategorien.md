# Kategorien

Endpunkte des Moduls Kategorien für die SPA. Was für alle Endpunkte gilt (Anmeldung, Fehlerantworten, Feldregeln,
Datenformate, Methoden und `version`), steht in der [API](../api.md).

Der Kategorienkatalog gehört dem Haushalt; Verträge und später Buchungen nutzen denselben
([ADR 0057](../entscheidungen/0057-ein-kategorienkatalog-je-haushalt.md)). Erreichbar ist er mit einer der Komponenten
`VERTRAGSUEBERSICHT` oder `FINANZUEBERSICHT`, sonst **403** `KEIN_ZUGRIFF` ([Komponenten](../api.md#komponenten)). Die
Fachbegriffe und ihre Namen in Code, API und Datenbank stehen im [Glossar](../glossar.md#kategorien). Die
Anforderungen (KT-…) stammen aus der [Spec Kategorien und Regeln](https://claude.ai/artifact/WYr71V65Gsi9KawSRRgtDr).

Anlegen, Ändern, Ausblenden und Löschen kommen mit
[#34](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/34).

## Fehlercodes

Nur die [allgemeinen Codes](../api.md#fehlerantworten).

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
  "ausgeblendet": false
}]
```

| Feld | Bedeutung |
|---|---|
| `id` | eigene ID im Haushalt; dieselbe Standardkategorie hat in jedem Haushalt eine andere |
| `version` | für das Ändern (#34), siehe [`version`](../api.md#fachendpunkte) |
| `schluessel` | bei Standardkategorien der Schlüssel, den die SPA übersetzt, siehe [Standardkategorien](#standardkategorien); sonst `null` |
| `name` | bei eigenen Kategorien der Name, höchstens 100 Zeichen, im Haushalt ohne Groß- und Kleinschreibung nur einmal; sonst `null`. Genau eins von `schluessel` und `name` ist gesetzt |
| `art` | `AUSGABE`, `EINNAHME` oder `UMBUCHUNG` (Geld zwischen eigenen Konten, zählt weder als Einnahme noch als Ausgabe; in der Oberfläche „Zwischen eigenen Konten“) |
| `fuerBuchungen`, `fuerVertraege` | wofür die Kategorie verwendet wird, mindestens eins; für Verträge nur bei `AUSGABE` |
| `farbe` | aus der festen Palette, siehe [Farben](#farben) |
| `ausgeblendet` | `true`: fehlt in der Auswahl neuer Zuordnungen; vorhandene bleiben (KT-6) |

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
| `MOBILFUNK_INTERNET` | `AUSGABE` | beides | `ORANGE` |
| `MITGLIEDSCHAFTEN` | `AUSGABE` | beides | `PINK` |
| `GEBUEHREN_BEITRAEGE` | `AUSGABE` | beides | `GELB` |
| `SONSTIGES` | `AUSGABE` | beides | `GRAU` |
| `LEBENSMITTEL` | `AUSGABE` | Buchungen | `GRUEN` |
| `WOHNEN` | `AUSGABE` | beides | `BLAU` |
| `MOBILITAET` | `AUSGABE` | beides | `ORANGE` |
| `GESUNDHEIT` | `AUSGABE` | beides | `PINK` |
| `FREIZEIT` | `AUSGABE` | beides | `VIOLETT` |
| `KLEIDUNG` | `AUSGABE` | Buchungen | `GELB` |
| `GEHALT` | `EINNAHME` | Buchungen | `GRUEN` |
| `UMBUCHUNG` | `UMBUCHUNG` | Buchungen | `GRAU` |

Eine neue Standardkategorie einer späteren Version bekommen nur neue Haushalte.

### Farben

`GRUEN`, `TUERKIS`, `BLAU`, `VIOLETT`, `PINK`, `ORANGE`, `GELB`, `GRAU`, `OLIV`, `INDIGO`, `PFLAUME`, `BRAUN`, in der
Reihenfolge der Palette der SPA (Schema `Kategoriefarbe`). Eine neue Kategorie bekommt die erste, die in ihrer Art noch
frei ist, sonst `GRAU`. Die SPA zeigt die Farbe nur neben dem Namen, nie allein.
