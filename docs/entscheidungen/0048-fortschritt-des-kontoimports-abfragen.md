# 0048 Fortschritt des Kontoimports abfragen

**Status:** angenommen, 2026-12-26 ([#322](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/322), Frontend
[#352](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/352)); Ausnahme von „keine `/api/**`-Abfragen ohne
Zutun des Nutzers“ in [0029](0029-restzeit-der-sitzung-als-header.md)

## Kontext

Kontoauszüge zu lesen dauert: eine PDF-Datei einige Sekunden, ein Import kann aus vielen Dateien bestehen. Im Request
würde der Nutzer warten, und ein Neustart des Backends bräche das Lesen ab. Wie der Datenexport
([0041](0041-datenexport-im-hintergrund.md)) liest deshalb ein Job im Hintergrund. Anders als beim Export wartet der
Nutzer aber auf das Ergebnis: Die SPA zeigt „1 von 3 Dateien gelesen“ und danach die Vorschau. Nach 0029 macht die SPA
keine `/api/**`-Abfragen ohne Zutun des Nutzers, weil jede die Sitzung verlängert.

## Entscheidung

- **Die SPA fragt den Import ab, solange er im Zustand `LESEN` ist**, alle 2 Sekunden mit
  `GET /api/finanzen/importe/{id}`, und nur, solange die Seite des Imports offen ist. Danach hört sie auf.
- **Kein Server-Sent Events und kein WebSocket:** Beides bräuchte eine offene Verbindung je Tab durch Proxy und
  Security-Kette, für Sekunden bis Minuten Wartezeit. Eine Abfrage ist ein gewöhnlicher Fachendpunkt mit allen
  bestehenden Regeln.
- **Der Job läuft alle 2 Sekunden** (`haushaltsbuch.kontoimport.zeitplan`) und liest, bis kein Import mehr eine
  ungelesene Datei hat, reihum eine Datei je Import. So wartet ein Nutzer höchstens 2 Sekunden, bis das Lesen beginnt,
  und ein Import mit vielen Dateien hält andere nicht auf.
- **Abfragen ändern den Import nicht:** Die Frist von 7 Tagen, nach der ein offener Import verfällt, zählt nur
  Änderungen.

## Folgen

- Während gelesen wird, bleibt die Sitzung offen. Das ist gewollt: Der Nutzer wartet vor dem Bildschirm. Die Zeit ist
  begrenzt, denn der Job liest eine Datei nach höchstens 2 Versuchen nicht mehr, und nach 3 Fehlversuchen des Imports
  ist er `FEHLGESCHLAGEN`.
- Der Job fragt die Datenbank alle 2 Sekunden ab, auch ohne Import; bei den wenigen offenen Importen ist das
  vernachlässigbar.
- Eine weitere Abfrage im Hintergrund braucht eine eigene Entscheidung; diese Ausnahme gilt nur für den Kontoimport.
