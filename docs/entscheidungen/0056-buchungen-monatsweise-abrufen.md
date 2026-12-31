# 0056 Buchungen monatsweise abrufen

**Status:** angenommen, 2026-12-31 ([#409](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/409)); ersetzt
[0047](0047-buchungen-nach-monaten-blaettern.md); Ausnahme von der Regel „Paging über `Pageable`“
([API](../api.md#fachendpunkte))

## Kontext

Mit [0047](0047-buchungen-nach-monaten-blaettern.md) kommen die Buchungen eines Kontos in Seiten aus ganzen Monaten mit
mindestens 50 Buchungen, weiter geht es mit „Ältere Buchungen anzeigen“. Mit importierten Auszügen über Jahre ist das
mühsam: Wer einen Monat von vor drei Jahren sucht, lädt Seite um Seite. Die Kennzahlen Einnahmen und Ausgaben der
Kontoseite (KO-8) gelten außerdem fest für den laufenden Monat und kommen mit dem Konto
(`BankkontoDetailsAntwort.aktuellerMonat`), nicht mit dem Monat, den der Nutzer gerade ansieht. Die Kontoseite blättert
deshalb künftig Monat für Monat und springt über eine Monatswahl in jeden Monat (KO-12).

## Entscheidung

- **Eine Antwort je Kalendermonat:** Ohne Suche liefert `GET /api/finanzen/bankkonten/{id}/buchungen` genau den Monat
  `?monat=` (ohne: den laufenden) mit allen seinen Buchungen, Anfangsbestand und Ausgleichen, auch wenn er keine hat.
  Ein Monat vor dem ersten oder nach dem letzten wählbaren gibt die nächstliegende Grenze.
- **Einnahmen und Ausgaben je Monat in der Liste:** Jeder Monat der Antwort hat `einnahmen` und `ausgaben`, gerechnet wie
  bisher `aktuellerMonat` (`finanzen.berechnung.Monatsbilanz`); `aktuellerMonat` am Konto entfällt.
- **Die Antwort nennt, was sich wählen lässt:** `ersterMonat`, `letzterMonat`, `laufenderMonat` und
  `monateMitBuchungen`. Die SPA kennt „heute“ nicht ([0010](0010-berechnungen-nur-im-backend.md)) und bekommt den
  laufenden Monat deshalb vom Backend.
- **Die Suche bleibt wie in 0047:** alle Treffer auf einmal, höchstens 200, `monat` gilt dann nicht.

## Folgen

- Jeder Monat lässt sich direkt öffnen, auch einer ohne Buchungen; die Monatswahl zeigt, welche Monate Einträge haben.
- Die Kennzahlen gehören zum angezeigten Monat; die SPA rechnet nichts.
- Für Grenzen und `monateMitBuchungen` lädt das Backend weiter die Tage aller Buchungen des Kontos, das tut es für den
  Kontostand ohnehin; ganze Buchungen nur für den einen Monat.
- Eine Antwort hat so viele Buchungen, wie der Monat hat; bei den Datenmengen eines Kontos ist das unkritisch.
- `naechsterMonat` und `aktuellerMonat` entfallen ohne Übergang: Das Backend wird vor der SPA veröffentlicht, die
  passende Version der SPA folgt mit demselben Milestone.
