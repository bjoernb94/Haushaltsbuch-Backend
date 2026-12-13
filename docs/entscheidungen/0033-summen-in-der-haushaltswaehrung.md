# 0033 Summen in der Haushaltswährung, Beträge passen sich beim Währungswechsel an

**Status:** angenommen, 2026-12-11 ([#30](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/30))

## Kontext

Jedes Fachobjekt hat eine Währung für alle seine Beträge, der Haushalt eine als Vorbelegung und Zielwährung der
Summen (ADR [0030](0030-waehrung-je-haushalt.md)); Kurse liefert die EZB, nur im Cache (ADR
[0031](0031-wechselkurse-nur-im-cache.md)). Mit den 13 Währungen des Designs (EUR, USD, GBP, CHF, DKK, SEK, NOK, PLN,
CZK, HUF, RON, ISK, TRY) gibt es zwei neue Fragen:

- Wie entstehen Summen über Objekte in verschiedenen Währungen, z.&nbsp;B. die Kosten aller Verträge im Jahr?
  Mit welchem Kurs, und was zeigt eine Summe, wenn die EZB nicht erreichbar ist?
- Nicht alle Währungen haben zwei Nachkommastellen (ISK hat keine). Ein Betrag von 12,50 ist in EUR gültig, in ISK
  nicht. Was passiert mit den Beträgen eines Objekts, wenn der Nutzer seine Währung ändert, auch mit den
  automatisch angelegten Stufen einer Preissteigerung (ADR [0022](0022-automatische-preiserhoehungen-speichern.md))?

## Entscheidung

- **Summen in der Haushaltswährung, umgerechnet beim Lesen:** Am Objekt steht der vereinbarte Betrag in seiner
  Währung; umgerechnete Beträge werden nie gespeichert (ADR [0014](0014-abgeleitete-werte-nicht-speichern.md)). Eine
  Summe rechnet jeden Betrag ungerundet mit dem Kurs **seines Tages** um und rundet erst die Summe, auf die Stellen der
  Haushaltswährung (ADR [0011](0011-rundung-von-geldbetraegen.md)): eine Abbuchung mit dem Kurs ihres Tages, eine
  künftige mit dem neuesten, ein Wert „Stand heute“ (Kosten pro Monat) mit dem heutigen. Beträge einzelner Objekte
  werden nie umgerechnet.
- **Ohne Kurs eine Teilsumme:** Fehlt ein Kurs (EZB nicht erreichbar, nichts im Cache), fehlt das ganze Objekt in
  der Summe, auch wenn sich einzelne seiner Beträge umrechnen ließen; die Antwort sagt es mit `unvollstaendig`. Dazu
  `umgerechnet` und `kursVom` (Tag des neuesten verwendeten Kurses) für den Hinweis auf die Umrechnung, je einmal für
  alle Summen einer Antwort, weil die SPA einen Hinweis zeigt. Eine Summe ist nie leer, ohne Objekte `0`.
- **Nachkommastellen je Währung** nach ISO 4217 (`Currency.getDefaultFractionDigits()`). Gespeichert bleibt
  `NUMERIC(19, 2)`. Mehr Stellen als die Währung lehnt die Aggregatregel `Nachkommastellen` des Objekts ab
  (Parameter `stellen`, für alle Module gleich, `shared.geld.Nachkommastellen`); eine Feldregel kann das nicht, die
  Währung ist ein anderes Feld. Jede Berechnung rundet auf die Stellen der Währung, auch die Stufen einer
  Preissteigerung.
- **Währungswechsel passt an statt abzulehnen:** Ändert sich die Währung eines Objekts, rundet das Backend beim
  Speichern alle seine Beträge kaufmännisch auf die Stellen der neuen Währung (aus 12,50 EUR werden 13 ISK), ohne
  umzurechnen. Automatische Stufen werden ebenso gerundet, nicht neu berechnet: Sie bleiben, wie der Nutzer sie
  gesehen hat, und gelöschte entstehen nicht neu (#162). Ohne Wechsel bleiben zu viele Stellen ein Fehler. Die
  Anpassung ist zentral (`shared.geld.Waehrungswechsel`), damit jedes Modul mit Beträgen sie gleich anwendet: Die
  Entity gibt jeden Betrag durch `angepasst`, bevor ihre Aggregatregeln laufen.

## Folgen

- Summen ändern sich mit den Kursen, auch ohne dass der Nutzer etwas ändert; vergangene Abbuchungen bleiben stabil,
  weil ihr Kurs feststeht. Ein Wechsel der Haushaltswährung ändert nur Summen, keine gespeicherten Daten.
- Ist die EZB beim ersten Bedarf nicht erreichbar, sind Summen mit Fremdwährungen unvollständig, statt die Anfrage
  scheitern zu lassen; Summen nur in der Haushaltswährung brauchen keinen Kurs.
- Der Wechsel der Währung eines Objekts verändert Beträge ohne Rückfrage, nur gerundet. Wer EUR auf ISK umstellt,
  meint meist einen anderen Betrag; den trägt er selbst ein, das Backend rät keinen Kurs.
- Rechnet ein Modul mit Beträgen, braucht es die Stellen der Währung (Verträge: `Preisprognose.nachkommastellen`);
  `Geld` hat keine rundenden Methoden ohne sie mehr.
- Die Regeln für einzelne Summen (welcher Tag, was zählt) stehen beim Endpunkt, für Verträge in
  [`docs/api/vertraege.md`](../api/vertraege.md#übersicht-der-verträge).
