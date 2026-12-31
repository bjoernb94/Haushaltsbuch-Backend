# 0047 Buchungen nach ganzen Monaten blättern

**Status:** ersetzt durch [0056](0056-buchungen-monatsweise-abrufen.md); angenommen, 2026-12-25
([#321](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/321)); Ausnahme von der Regel „Paging über
`Pageable`“ ([API](../api.md#fachendpunkte))

## Kontext

Die Kontoseite zeigt die Buchungen nach Monaten, neueste zuerst, mit einer Summe je Monat (KO-2). Ein Konto mit
Kontoauszügen über Jahre hat schnell einige tausend Buchungen, die Liste braucht also Seiten. Mit `Pageable` endet eine
Seite nach einer festen Zahl von Buchungen, meist mitten in einem Monat. Die SPA sähe dann nur einen Teil des Monats und
müsste die Summe selbst bilden oder sie für einen halben Monat zeigen; Berechnungen gehören aber ins Backend
([0010](0010-berechnungen-nur-im-backend.md)). Dazu kommen Anfangsbestand und Ausgleich, die nicht gespeichert sind
([0045](0045-kontostand-aus-bekanntem-kontostand.md)) und sich mit `Pageable` und der Datenbank nicht zählen lassen.

## Entscheidung

- **Eine Seite besteht aus ganzen Monaten:** Sie sammelt Monate, neueste zuerst, bis mindestens 50 gespeicherte
  Buchungen zusammen sind (`finanzen.buchung.ansicht.Buchungsliste`). Ein Monat mit mehr Buchungen kommt ganz.
- **Weiter mit dem Monat statt mit einer Seitennummer:** Die Antwort nennt `naechsterMonat`, die SPA fragt die nächste
  Seite mit `?monat=` ab. Monate ohne Buchungen fehlen; kommt eine Buchung hinzu oder fällt eine weg, verschieben sich
  die folgenden Seiten nicht.
- **Eine Suche liefert alle Treffer auf einmal,** ohne Seiten. Die Summen gelten dann nur für die Treffer.

## Folgen

- Jede Monatssumme enthält alle Buchungen ihres Monats; die SPA rechnet nichts.
- Eine Seite kann deutlich mehr als 50 Buchungen haben. Bei den Datenmengen eines Kontos ist das unkritisch.
- Für die Einteilung lädt das Backend die Tage aller Buchungen des Kontos, das tut es für den Kontostand ohnehin;
  ganze Buchungen nur für die Monate der Seite.
- Andere Listen bleiben bei `Pageable`; eine weitere Liste nach Monaten braucht keinen neuen Eintrag, wenn sie dieselbe
  Regel verwendet.
