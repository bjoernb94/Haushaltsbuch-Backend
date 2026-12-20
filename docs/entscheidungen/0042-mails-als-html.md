# 0042 Mails als HTML mit Textfassung

**Status:** angenommen, 2026-12-20 ([#82](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/82)); ersetzt in
[0040](0040-mailversand.md), dass Mails nur aus Text bestehen

## Kontext

[0040](0040-mailversand.md) verschickt reinen Text. Die erste Mail, der Datenexport
([0041](0041-datenexport-im-hintergrund.md)), soll aussehen wie das Haushaltsbuch, damit Nutzer sie erkennen und der
Hinweis zum Umgang mit der Datei auffällt.

## Entscheidung

- **Beides in einer Mail** (`multipart/alternative`): HTML im Design des Haushaltsbuchs und der reine Text für Clients
  ohne HTML. Je Vorlage und Sprache gibt es zwei Dateien; ein Test vergleicht ihren Wortlaut.
- **Weiter ohne Template-Engine:** Platzhalter genügen. Werte werden im HTML maskiert. Kopf, Karte und Fuß stehen einmal
  in `rahmen.html`, eine Vorlage enthält nur ihren Inhalt.
- **Nichts wird nachgeladen:** Das Logo mit Schriftzug ist ein Bild in der Mail, die Schrift kommt vom System. Es gibt
  keine Links und keine Zählpixel.
- **Tabellen und Inline-Styles**, weil Mailprogramme kein modernes CSS können. Immer hell, einen dunklen Modus gibt es
  nicht.

## Folgen

- Jede Änderung am Text betrifft zwei Dateien je Sprache.
- Farben stehen fest in den Vorlagen und müssen mit dem Design der SPA von Hand angepasst werden.
- Mailprogramme stellen die Mail unterschiedlich dar; prüfen lässt sich das nur von Hand.
