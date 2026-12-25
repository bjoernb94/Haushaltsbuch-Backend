# 0046 Datenexport mit Buchungen bleibt ein Anhang

**Status:** angenommen, 2026-12-24 ([#320](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/320)); beantwortet
die offene Frage aus [0041](0041-datenexport-im-hintergrund.md)

## Kontext

Der Datenexport kommt als ZIP im Anhang einer Mail ([0041](0041-datenexport-im-hintergrund.md)). Dort steht offen, ob
das noch reicht, wenn große Bestände dazukommen, z.&nbsp;B. Buchungen: Viele Mailserver nehmen Anhänge nur bis 10 bis
25&nbsp;MB an. Ein Haushalt mit mehreren Konten sammelt über Jahre einige tausend Buchungen je Konto.

## Entscheidung

- **Weiter als Anhang:** Buchungen und bekannte Kontostände kommen als zwei weitere CSV-Dateien (`buchungen`,
  `bekannte_kontostaende`) ins ZIP, ohne Link, Ablage oder Ablaufdatum.
- **Begründet mit einem Test:** Buchungen sind kurze Zeilen und lassen sich gut packen. 20.000 Buchungen mit langen
  Verwendungszwecken bleiben gepackt unter 10&nbsp;MB (`BuchungExportTests`).

## Folgen

- Für Haushalte, die deutlich mehr Buchungen haben, kann der Export am Mailserver scheitern; der Nutzer sieht dann
  `FEHLGESCHLAGEN`. Kommt das vor oder kommen andere große Bestände dazu (z.&nbsp;B. Kontoauszüge als Dateien), ist die
  Frage neu zu stellen.
- Berechnete Buchungen (Anfangsbestand, Ausgleich) fehlen im Export wie alle berechneten Werte; sie lassen sich aus den
  Dateien nachrechnen.
