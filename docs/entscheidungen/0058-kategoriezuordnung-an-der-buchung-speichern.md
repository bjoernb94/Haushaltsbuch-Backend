# 0058 Kategoriezuordnung an der Buchung speichern

**Status:** angenommen, 2027-01-02, mit [#417](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/417)
(Ausnahme zu ADR [0014](0014-abgeleitete-werte-nicht-speichern.md))

## Kontext

Buchungen bekommen Kategorien aus dem Katalog des Haushalts ([0057](0057-ein-kategorienkatalog-je-haushalt.md)), von
Hand oder später durch Regeln ([Spec Kategorien und Regeln](https://claude.ai/artifact/WYr71V65Gsi9KawSRRgtDr)).
Was eine Regel zuordnet, ließe sich nach ADR 0014 bei jedem Lesen neu berechnen. Dann änderte jede neue oder
geänderte Regel still die Kategorien vergangener Monate, und eine von Hand gesetzte Kategorie müsste trotzdem
gespeichert werden. Die Spec will, dass Regeln vorhandene Buchungen nur auf Wunsch des Nutzers neu bewerten.

## Entscheidung

Die Buchung speichert ihre Kategorie (`buchung.kategorie_id`, nur die ID ohne Fremdschlüssel,
[0005](0005-keine-fremdschluessel-ueber-module.md)) und deren Herkunft (`kategorie_herkunft`: `VON_HAND` oder
`REGEL`), auch wenn eine Regel sie gesetzt hat. Ohne Kategorie ist die Buchung offen und hat keine Herkunft; einen
eigenen Zustand „bewusst ohne Kategorie“ gibt es nicht, weil die Oberfläche ihn nicht von einer offenen Buchung
unterscheiden könnte.

- Nur eine andere Kategorie als die gespeicherte gilt als von Hand gesetzt. Wer nur den Namen ändert, macht aus einer
  Zuordnung durch eine Regel keine von Hand.
- Die Kategorie gehört nicht zu dem, was ein Kontoimport vergleicht: Ändert sich nur sie, steigt der `buchungsstand`
  des Kontos nicht, und die Vorschau eines offenen Imports bleibt gültig. Die `version` der Buchung steigt wie sonst.
- Zusammenführen beim Import und das Löschen des Imports lassen die Kategorie einer Buchung von Hand stehen.

## Folgen

- Kategorien vergangener Buchungen ändern sich nur, wenn der Nutzer es will: von Hand, beim Löschen einer Kategorie
  mit Ersatz oder, mit den Regeln, beim ausdrücklichen Neuanwenden.
- Eine Kategorie lässt sich nicht löschen, solange Buchungen sie nutzen, ohne dass alle auf einen Ersatz wechseln,
  auch in Konten, die der Nutzer nicht sieht (`KategorieErsetzt`).
- Entfernt der Nutzer eine Kategorie, die eine Regel gesetzt hat, ist die Buchung wieder offen, und dieselbe Regel
  kann sie beim Neuanwenden wieder zuordnen. Abhilfe ist, die Regel genauer zu fassen oder eine Kategorie zu wählen.
- Die Datenbank sichert, dass Kategorie und Herkunft nur zusammen gesetzt sind (`buchung_kategorie_mit_herkunft`).
