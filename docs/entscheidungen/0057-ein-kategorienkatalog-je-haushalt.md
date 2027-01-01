# 0057 Ein Kategorienkatalog je Haushalt

**Status:** angenommen, 2027-01-01 ([#414](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/414))

## Kontext

Bisher hatten nur Verträge Kategorien (`vertrag_kategorie`): sieben Standardkategorien mit `haushalt_id IS NULL` und
festen IDs für alle Haushalte, dazu vorbereitet eigene eines Haushalts. Buchungen sollen nun ebenfalls Kategorien bekommen,
und ein Haushalt soll dieselbe Kategorie (z.&nbsp;B. „Versicherung“) für Verträge und Buchungen nutzen, sie umbenennen,
einfärben oder ausblenden können ([Spec Kategorien und Regeln](https://claude.ai/artifact/WYr71V65Gsi9KawSRRgtDr)).
Standardkategorien, die allen Haushalten gemeinsam gehören, lassen sich weder je Haushalt ändern noch mit `@TenantId`
trennen ([0006](0006-haushaltstrennung-per-tenantid.md)). Vertrags- und Finanzübersicht werden einzeln gebucht.

## Entscheidung

- **Eigenes Modul `kategorien`** mit der Tabelle `kategorie`. `vertraege` und später `finanzen` hängen von ihm ab, nicht
  umgekehrt; sie speichern nur die ID der Kategorie, ohne Fremdschlüssel ([0005](0005-keine-fremdschluessel-ueber-module.md)).
- **Jeder Haushalt hat einen eigenen Katalog**, auch die Standardkategorien sind Kopien mit eigener ID. Sie entstehen
  beim Anlegen des Haushalts (Ereignis `HaushaltAngelegt`) und beim Umstieg per Migration; feste IDs gibt es nicht mehr.
  Standardkategorien erkennt die SPA am `schluessel` und übersetzt sie; eine neue bekommen nur neue Haushalte.
- **Eine Kategorie hat Art und Verwendung:** `AUSGABE`, `EINNAHME` oder `UMBUCHUNG`, dazu für Buchungen und/oder
  Verträge (Verträge nur bei Ausgaben), eine Farbe aus der festen Palette und „ausgeblendet“.
- **Zugriff mit einer der beiden Komponenten:** `/api/kategorien` ist erreichbar, wenn der Haushalt die Vertrags- oder
  die Finanzübersicht gebucht hat (`shared.GemeinsamerBereich`).
- **Die Reihenfolge ist fest:** Art, dann Standardkategorien in der Reihenfolge des Enums, dann eigene nach Namen. Eine
  Spalte für eine eigene Reihenfolge gibt es nicht.

## Folgen

- Ein Haushalt ändert seine Kategorien, ohne andere zu berühren; die Trennung läuft wie bei allen Fachdaten über
  `@TenantId`, Tabellen mit gemischten Zeilen gibt es keine mehr.
- Jeder Haushalt hat 15 Zeilen mehr; das ist unerheblich.
- Löscht ein Nutzer eine Kategorie, muss das Modul prüfen, ob Verträge oder Buchungen sie verwenden; ohne Fremdschlüssel
  geht das nur über die Anwendung (mit [#34](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/34)). Beim Zuordnen
  sperrt das Modul die Kategorie zum Lesen, damit sie nicht gleichzeitig verschwindet.
- Die heutige SPA kennt nur die sieben alten Schlüssel; `GET /api/vertraege/kategorien` liefert ihr bis
  [#416](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/416) nur diese und eigene.
- Die Migration bricht ab, wenn es schon eigene Vertragskategorien gibt; die gab es bisher nirgends.
