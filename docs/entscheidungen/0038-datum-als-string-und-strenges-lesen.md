# 0038 Datum in Anfragen als String, Request-Bodys streng lesen

**Status:** angenommen, 2026-12-18 ([#302](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/302))

## Kontext

Mit Sprache und Format (ADR [0036](0036-sprache-und-format-am-nutzer.md)) liest die SPA Eingaben im Format des
Nutzers (`17.12.2026`, `1.234,50`) und schickt sie kanonisch an die API. Ein Fehler dabei darf nicht als anderer Wert
in der Datenbank landen. Jackson nahm aber vieles still an: `"1"` und `1.0` für Ganzzahlen, `1` und `"true"` für
Wahrheitswerte, `0` als Enum, `""` als `null` bei Datum und Zahlen, unbekannte Felder ohne Meldung, eine Zahl als
Datum (Tage seit 1970).

Ein Datum in falscher Form (`17.12.2026`) war bisher `ANFRAGE_UNGUELTIG`: Jackson bricht beim ersten Fehler ab, die
Antwort nennt weder Feld noch Regel, und die übrigen Feldfehler fehlen. Für Dezimalwerte haben wir dasselbe Problem
schon gelöst (ADR [0037](0037-dezimalwerte-als-string.md)).

Abgewogen fürs Datum:

- **`LocalDate` und den Lesefehler auf ein Feld abbilden:** keine Änderung an den DTOs, aber nur ein Fehler je
  Antwort, und die Fehlerbehandlung müsste Pfade aus Jackson-Ausnahmen bauen.
- **String mit Feldregel** wie bei Dezimalwerten: Das Datum wird ein Feldfehler mit den übrigen zusammen, Regel und
  Muster stehen in der OpenAPI. Kostet die Umstellung der Anfragen.

## Entscheidung

- **Datum in Anfragen als String** mit der Feldregel `Datum` (`shared.zeit.Datum`): Form `JJJJ-MM-TT`, Muster
  `^[0-9]{4}-[0-9]{2}-[0-9]{2}$`, und ein Tag, den es gibt (`2026-02-30` nicht). Sie steckt in `PlausiblesDatum`,
  dessen Grenzen einen ungültigen String nicht prüfen, sodass er nur `Datum` bekommt. Eine falsche Form ist **400**
  `VALIDIERUNG` mit dem Feldfehler `Datum` (Parameter `muster`), wie `Dezimalzahl`. In der OpenAPI bleibt das Feld
  `format: date` und bekommt das Muster als `pattern`.
- **Ein Datum ist kein Text:** nicht bereinigt (`Datum` trägt `@Unbereinigt`), Leerraum und `""` sind der Feldfehler
  `Datum`, nicht `null`. Ebenso Dezimalwerte (`Dezimalzahl` trägt `@Unbereinigt`): Bisher entfernte das Backend
  Leerraum und machte `""` zu `null` wie bei Texten; jetzt ist beides der Feldfehler `Dezimalzahl`.
- **Antworten** behalten `LocalDate` (ISO-8601).
- **Jackson liest streng** (`shared.eingabe.StrengesLesen`): Jeder Wert muss den JSON-Typ seines Felds haben, sonst
  **400** `ANFRAGE_UNGUELTIG`. Abgelehnt werden unbekannte Felder, Strings für Zahlen und Wahrheitswerte, Zahlen für
  Wahrheitswerte und Enums, Kommazahlen für Ganzzahlen, `""` für alles außer Texten, ein einzelner Wert statt einer
  Liste und `null` für primitive Felder. Die Grenze: Falscher JSON-Typ ist `ANFRAGE_UNGUELTIG`, richtiger Typ mit
  ungültigem Wert ist ein Feldfehler. Ausnahme bleiben unbekannte Enum-Werte (`ANFRAGE_UNGUELTIG`), außer bei den
  Feldern, die schon ein `String` mit Feldregel sind (`waehrung`, `sprache`, `format`).

## Folgen

- **Inkompatible Änderung der API** für Clients, die mehr schicken als die OpenAPI beschreibt: Ein unbekanntes Feld
  ist jetzt `ANFRAGE_UNGUELTIG`. Die SPA schickt nur Felder aus den erzeugten Typen.
- Die Request-DTOs der Verträge haben `String`-Felder für Datumswerte; Schnittstellen wie `Preisangabe` liefern den
  Wert zusätzlich als `LocalDate` (`…AlsDatum()`, über `shared.zeit.Datumswerte.wert`), damit Regeln und Berechnung
  unverändert mit `LocalDate` arbeiten.
- Neue Fachmodule nehmen Datumswerte in Anfragen als `String` mit `@PlausiblesDatum`, nie `LocalDate`: Jackson läse
  sonst wieder `""` als `null` und meldete die falsche Form ohne Feld.
