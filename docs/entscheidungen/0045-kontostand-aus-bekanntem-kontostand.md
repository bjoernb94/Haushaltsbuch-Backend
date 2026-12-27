# 0045 Kontostand aus einem bekannten Kontostand berechnen

**Status:** angenommen, 2026-12-24 ([#320](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/320)); wendet
[0014](0014-abgeleitete-werte-nicht-speichern.md) auf den Kontostand an; Ausgleiche und Auszüge ergänzt durch
[0050](0050-salden-der-auszuege-als-kette.md); ein bekannter Kontostand je Konto ersetzt durch
[0052](0052-salden-in-einer-tabelle.md)

## Kontext

Der Kontostand eines Bankkontos soll immer die Summe seiner Buchungen sein, damit keine Summe entsteht, die keine
Buchung erklärt. Auszüge sind aber selten lückenlos: Ältere fehlen, CSV-Dateien haben oft keinen Saldo, und Buchungen
von Hand stehen noch in keinem Auszug. Die Spec sieht deshalb zwei berechnete Buchungen vor, Anfangsbestand und
Ausgleich. Beide hängen davon ab, welche Auszüge schon importiert sind; kommen ältere dazu, rückt der Anfangsbestand
weiter zurück (KS-4). Gespeichert müssten sie bei jedem Import, jeder Buchung von Hand und jedem gelöschten Import
nachgezogen werden.

## Entscheidung

- **Gespeichert ist ein bekannter Kontostand, nicht der Anfangsbestand:** höchstens einer je Konto, mit Tag, Betrag und
  Quelle (`AUSZUG` oder `EINGABE`), in `bankkonto_kontostand`. Ein Saldo aus einem Auszug ersetzt einen eingegebenen
  (KS-12).
- **Berechnet beim Lesen** (`finanzen.berechnung.Kontoberechnung`, ohne Spring und Datenbank): Anfangsbestand ist der
  bekannte Kontostand minus alle Buchungen bis zu seinem Tag, die in einem Auszug stehen; er steht am Tag vor der
  ersten Buchung, höchstens am Tag des bekannten Kontostands. Kontostand ist Anfangsbestand plus alle Buchungen.
  Buchungen von Hand zählen beim Zurückrechnen nicht, sonst hätten sie keine Wirkung (KS-10). Ausgleiche kommen mit
  der Import-Vorschau ([#323](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/323)).
- **Erste Buchung von Hand:** Sie fragt nach dem Kontostand davor (BE-6); er wird zum bekannten Kontostand am Vortag.
  Der Tag bleibt, auch wenn die Buchung verschoben wird; korrigiert wird nur der Betrag (KB-7). Wird die letzte
  Buchung eines Kontos ohne Auszug gelöscht, entfällt er, und die nächste Buchung fragt neu.
- **Buchungsstand statt Version:** Jede Änderung an Buchungen, bekanntem Kontostand und Importen erhöht
  `bankkonto.buchungsstand`, nicht die `version` des Kontos. Sonst gäbe eine neue Buchung beim gleichzeitigen
  Bearbeiten des Kontos einen Konflikt. Die Import-Vorschau erkennt am Buchungsstand, dass sie veraltet ist
  ([#325](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/325)). Der bekannte Kontostand liegt aus demselben
  Grund in einer eigenen Tabelle und nicht am Konto.
- **Eine Änderung nach der anderen:** Wer die Buchungen eines Kontos ändert, sperrt dessen Zeile bis zum Ende der
  Transaktion. So legen zwei gleichzeitige erste Buchungen nicht beide einen Kontostand an.

## Folgen

- Nichts veraltet: Ein älterer Auszug, eine gelöschte Buchung oder ein korrigierter Kontostand wirken beim nächsten
  Lesen, ohne Migration oder Nachrechnen.
- Jedes Lesen eines Kontos lädt Datum, Betrag und Herkunft aller seiner Buchungen, die Liste der Konten die aller
  sichtbaren. Bei den Datenmengen eines Haushalts ist das unkritisch; wird es zu langsam, braucht es einen neuen
  Eintrag.
- Die Fälle der Berechnung sind Dateien (`src/test/resources/finanzen/berechnung`), damit die Import-Vorschau sie um
  Auszüge erweitern kann, ohne Tests umzuschreiben.
- Vor dem bekannten Kontostand lässt sich nichts buchen, was vor dem Anfangsbestand läge: Die SPA zeigt den ersten
  erlaubten Tag (`ersterBuchungstag`).
