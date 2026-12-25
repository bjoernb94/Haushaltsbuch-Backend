# 0041 Datenexport im Hintergrund, als Anhang einer Mail

**Status:** angenommen, 2026-12-20 ([#82](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/82)); Frage nach großen
Beständen beantwortet in [0046](0046-datenexport-mit-buchungen-als-anhang.md)

## Kontext

Nutzer sollen alle ihre Daten herunterladen können (Art. 15 und 20 DSGVO). Zusammenstellen und Verschicken hängen an
Keycloak und am Mailserver, die beide ausfallen können; im Request müsste der Nutzer darauf warten. Bisher gibt es
keine Jobs, und [0028](0028-ereignisse-synchron.md) verarbeitet auch Ereignisse nur synchron. Kein Modul kennt die
Tabellen eines anderen ([0001](0001-modularer-monolith.md), [0005](0005-keine-fremdschluessel-ueber-module.md)).

## Entscheidung

- **Auftrag in der Datenbank, Job mit `@Scheduled`:** `POST` legt nur eine Zeile in `nutzer_datenexport` an, höchstens
  eine je Nutzer. Ein Job im selben Prozess sucht alle 10 Sekunden fällige Aufträge und arbeitet sie nacheinander ab.
  Offene Aufträge überstehen so einen Neustart, ohne Queue, Quartz oder `@Async`. Für Ereignisse zwischen Modulen gilt
  weiter 0028.
- **Drei Versuche:** sofort, nach 1 Minute, nach weiteren 5 Minuten, danach `FEHLGESCHLAGEN`. Der Versuch zählt, bevor
  er beginnt, damit ein Export, an dem das Backend abstürzt, nicht endlos wiederholt wird.
- **Lieber doppelt als gar nicht:** Stürzt das Backend zwischen Versand und Vermerk ab, geht die Mail noch einmal raus.
- **Als Anhang, nicht als Link:** Ein Link bräuchte eine Datei auf dem Server, ein Ablaufdatum und einen Schutz des
  Abrufs. Das ZIP entsteht im Speicher und wird nirgends abgelegt.
- **Empfänger aus Keycloak, bei jedem Versuch:** Die Adresse steht nicht im Auftrag, und eine inzwischen geänderte gilt
  sofort.
- **Ohne Passwortabfrage:** Die Mail geht nur an die Adresse des Kontos. Wer eine fremde Sitzung nutzt, bekommt die
  Daten nicht, und der Besitzer erfährt davon.
- **Höchstens alle 24 Stunden**, gezählt ab dem Versand, damit niemand das Backend oder ein Postfach flutet. Die DSGVO
  nennt keine feste Grenze, nur „angemessene Abstände“ (Erwägungsgrund 63); länger sollte die Sperre nicht sein, weil
  sich die Daten laufend ändern. Nach einem Fehlschlag gilt sie nicht. Das Backend setzt sie durch und nennt ihr Ende
  (`erneutMoeglichAb`); die SPA kennt die Dauer nicht.
- **`Exportquelle` je Modul:** Jedes Modul liefert fertige CSV-Dateien mit festen, fachlichen Spalten; `nutzer` packt sie
  nur ein. Ein Architekturtest verlangt sie von jedem Modul mit Haushaltsdaten.
- **CSV in einem festen Format**, unabhängig von Sprache und Format des Kontos: Komma, UTF-8 mit BOM (sonst liest Excel
  Umlaute falsch), Datum `JJJJ-MM-TT`, Dezimalpunkt. Maschinenlesbar geht vor „öffnet sich per Doppelklick“; den Import
  erklärt `LIESMICH.txt`, die auch die Formatversion nennt.

## Folgen

- „Verschickt“ heißt nur, dass der Mailserver die Mail angenommen hat. Geht sie danach verloren, muss der Nutzer die
  Sperre abwarten oder sich an den Betreiber wenden.
- Bis [#52](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/52) ist die E-Mail-Adresse unbestätigt: Wer sich
  bei der Registrierung vertippt hat, schickt seine Daten an ein fremdes Postfach. Das nehmen wir bewusst hin.
- Das ZIP ist nicht verschlüsselt und liegt danach im Postfach und beim Mailanbieter; die Mail weist darauf hin.
- Sehr große Exporte scheitern an der Größengrenze des Mailservers. Bei Verträgen ist das nicht zu erwarten; kommen
  große Bestände dazu (z.&nbsp;B. Buchungen), ist die Frage neu zu stellen.
- Der Job setzt ein einziges laufendes Backend voraus. Bei mehreren verhindert die gesperrte Zeile doppelte Versuche,
  nicht aber, dass ein langer Versuch nach der Pause ein zweites Mal beginnt.
- Werte stehen unverändert in der CSV, auch wenn eine Tabellenkalkulation sie als Formel läse (`=…`): Es sind die
  eigenen Daten des Haushalts.
