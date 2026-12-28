# 0053 Einen übernommenen Import als Ganzes löschen

**Status:** angenommen, 2026-12-28 ([#326](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/326)); ersetzt
in [0052](0052-salden-in-einer-tabelle.md) „KS-12 beim Speichern“

## Kontext

Ein übernommener Import lässt sich nur als Ganzes löschen (IL-3). Danach soll das Konto so dastehen wie vorher:
Buchungen, die nur dieser Import gebracht hat, sind weg, zusammengeführte Buchungen von Hand haben ihre Angaben
zurück (IL-4), Buchungen, die auch ein anderer Import enthält, bleiben (IL-5), und Kontostand, Stand und
Anfangsbestand werden neu berechnet (IL-6).

Drei Dinge hat die Übernahme bisher endgültig verändert:

- **Ersetzte Kontostände:** Die Übernahme löschte jeden eingegebenen Saldo, den ein Saldo aus einem Auszug am selben
  Tag oder später ersetzt (KS-12, [0052](0052-salden-in-einer-tabelle.md)). Beginnt ein Konto mit Buchungen von Hand
  und dem Kontostand davor (BE-6), stünde es nach dem Löschen des ersten Imports ohne Kontostand da.
- **Der Name von Hand:** Eine zusammengeführte Buchung behält ihren Namen, den der Nutzer danach aber leeren kann
  (BU-4). Dann wäre der Name von Hand verloren.
- **Buchungen von Hand ohne Saldo:** Erfasst der Nutzer nach dem ersten Import Buchungen von Hand, fragt keine nach
  dem Kontostand davor, weil das Konto schon einen Saldo hat. Ohne den Import blieben sie ohne Saldo.

Buchungen auf „Beim Import löschen“ (KS-11) hat der Nutzer bewusst gelöscht; sie kommen nicht zurück.

## Entscheidung

- **KS-12 beim Lesen:** Ein ersetzter eingegebener Saldo bleibt gespeichert. `finanzen.saldo.Salden` lässt beim
  Lesen jeden eingegebenen weg, auf dessen Tag oder später ein Saldo aus einem übernommenen Auszug fällt. Fehlt der
  Auszug, zählt der eingegebene von selbst wieder. Es gibt keine Markierung, die nach dem Löschen eines Imports
  falsch stehen bleiben könnte. Der neueste Saldo ist nie ein ersetzter; „Konto bearbeiten“ (KB-7) bleibt deshalb,
  wie es ist.
- **Name von Hand gespeichert:** Beim Zusammenführen bleibt neben Tag und Verwendungszweck auch der Name von Hand
  gespeichert (`buchung.urspruenglicher_name`).
- **Ein Plan für Vorschau und Löschen:** `finanzen.buchung.Buchungsruecknahme` berechnet aus den Auszügen des
  Imports, welche Buchungen gelöscht werden (sie stehen in keinem anderen Auszug), welche wieder Buchungen von Hand
  sind und welche nur ihre Zuordnung verlieren. Die Rückfrage (`GET …/loeschvorschau`) und das Löschen rechnen mit
  diesem Plan, wie Vorschau und Übernahme mit dem `Uebernahmeplan`.
- **Kontostand vor der ersten Buchung:** Bleiben Buchungen, aber kein Auszug und kein Kontostand vor der ersten
  Buchung, wird der Kontostand am Tag vor der ersten verbliebenen Buchung zu diesem (BE-6). Berechnet wird er mit
  dem Stand vor dem Löschen, Buchungen und Ausgleiche bis zu diesem Tag eingeschlossen. Danach ändert sich der
  Kontostand nur um die gelöschten Buchungen nach diesem Tag. Bleibt keine Buchung, entfällt der Kontostand vor der
  ersten Buchung, wie beim Löschen der letzten Buchung.
- **Ein Endpunkt zum Löschen:** `DELETE /api/finanzen/importe/{id}` verwirft einen offenen Import wie bisher und
  löscht einen übernommenen. Die Zeile des Kontos ist dabei gesperrt wie bei der Übernahme, und der Buchungsstand
  steigt; die Vorschau eines offenen Imports am selben Konto ist danach veraltet (PR-12). Ohne `version`: Das Löschen
  wirkt sofort (IL-3).
- **Zeitpunkt der Übernahme:** Der Import speichert, wann er übernommen wurde (`kontoimport.uebernommen_am`). Das
  ist das Datum in der Liste „Importe“ (IL-1) und in der Rückfrage.

## Folgen

- In `bankkonto_saldo` stehen auch eingegebene Salden, die nicht zählen. Wer die Tabelle direkt liest, z.&nbsp;B. im
  Datenexport, sieht sie; zählen tun sie nur über `Salden`.
- Die Anzahl der Buchungen eines Imports wird bei jedem Abruf gezählt. Sie kann sinken, wenn ein überschneidender
  Import gelöscht wird, und weicht von der Zahl bei der Übernahme ab, weil zugeordnete und zusammengeführte Buchungen
  mitzählen.
- Löschen und wieder importieren ergibt dieselben Buchungen. Eigene Namen gelöschter Buchungen gehen dabei verloren
  (IL-7).
