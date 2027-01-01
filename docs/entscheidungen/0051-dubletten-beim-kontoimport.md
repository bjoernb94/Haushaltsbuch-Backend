# 0051 Dubletten beim Kontoimport nach Rangfolge der Dateien erkennen

**Status:** angenommen, 2026-12-27 ([#324](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/324)); ersetzt
in [0050](0050-salden-der-auszuege-als-kette.md) die Übergangsregel bei Überschneidung; ergänzt 2027-01-01 um die
Angaben der Bank aus mehreren Dateien ([#412](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/412));
ergänzt 2027-01-01 um das Vervollständigen vorhandener Buchungen
([#413](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/413))

## Kontext

Die Import-Vorschau soll zeigen, welche gelesenen Buchungen schon im Konto stehen (Spec „Dubletten“, PR-3, PR-4,
PR-11). Bis hierher galt eine Buchung als vorhanden, wenn ihr Tag schon in einem Auszug lag
([0050](0050-salden-der-auszuege-als-kette.md)). Das reicht nicht: Eine Buchung von Hand ist kein Auszug, und an einem
abgedeckten Tag kann eine Buchung neu sein. Ein Import kann außerdem dieselben Buchungen mehrfach enthalten, etwa als
CSV und als PDF desselben Monats. Die Dateien schreiben den Text verschieden: Der Umsatzanzeige als PDF fehlen
Leerzeichen, und nicht jede Datei hat einen Saldo. Welche Datei dann zählt, entscheidet über Text, Saldo und Ausgleich.

## Entscheidung

- **Abgleich ohne Auswahl:** `finanzen.kontoimport.vorschau.Dublettenabgleich` sucht die Treffer, ohne Spring und
  unabhängig von der Auswahl des Nutzers. Die Auswahl bestimmt nur, was aus einem Treffer wird
  (`Vorschauberechnung`). So bleiben Treffer stabil, während der Nutzer wählt.
- **Rangfolge der Dateien:** Die Dateien werden nacheinander abgeglichen, jede mit dem Konto und mit den Zeilen der
  Dateien vor ihr, die selbst keinen Treffer haben. Vorne steht eine Datei mit Saldo, dann eine CSV, dann die, die
  früher beginnt, dann die früher hochgeladene. Die Dubletten bekommt so die Datei ohne Saldo; ihr Saldo fehlt nicht,
  wenn sie ausgelassen wird. Sind beide gleich gut, gilt die CSV mit dem besseren Text. Zusammengeführt gilt der Text
  der Datei, die vorne steht.
- **Nach Anzahl:** Jede Zeile gehört zu höchstens einem Gegenstück, jedes Gegenstück je Datei zu höchstens einer
  Zeile; Zeilen derselben Datei sind keine Gegenstücke füreinander.
- **Stufen:** eindeutig (gleicher Tag, Betrag und Text), dann unsicher schon importiert (gleicher Tag und Betrag),
  dann unsicher von Hand (gleicher Betrag, ohne Grenze in Tagen, das nächstliegende Datum zuerst, bis zum letzten Tag
  des Imports). Text sind Name laut Bank und Verwendungszweck ohne Leerraum.
- **Nur aus Dubletten** (PR-11) ist eine Datei, deren Zeilen alle schon in einem Auszug stehen, im Konto oder in
  einer anderen Datei. Treffer mit Buchungen von Hand zählen nicht: Erst die Datei bringt sie in einen Auszug. Nur eine
  solche Datei lässt sich auslassen, voreingestellt ist sie es; dann zählen auch ihr Zeitraum und Saldo nicht.
- **Angaben der Bank ergänzen** (#412): Buchungstext, Mandat, Referenz und IBAN der Gegenseite zählen für Dubletten
  nicht und entscheiden nichts an der Rangfolge. Steht eine Buchung, die erst dieser Import ins Konto bringt (neu
  oder zusammengeführt von Hand), in mehreren Dateien, kommt jede dieser Angaben aus der ersten Datei in der
  Rangfolge, die sie nennt; Tag, Name und Verwendungszweck bleiben die der vorderen
  (`finanzen.kontoimport.vorschau.Zusammenfuehrung`). Auch eine ausgelassene Datei ergänzt, aber nur über eindeutige
  Treffer, weil über ihre Zeilen niemand entschieden hat. Eine „Beide behalten“-Dublette ergänzt nichts.
- **Vorhandene Buchungen vervollständigen** (#413, Spec OF-1): Eine Buchung, die schon aus einem Auszug im Konto
  steht, bekommt über jede eindeutige Dublette, zusammengeführt oder in einer ausgelassenen Datei, ihre leeren
  Angaben der Bank gefüllt, in derselben Rangfolge; vorhandene Werte bleiben. Unsichere Treffer, „Beide behalten“
  und Buchungen von Hand vervollständigen nichts. Bringt ein Import weder neue noch mit einer Buchung von Hand
  zusammengeführte Buchungen, zählt keine seiner Dateien mit Zeitraum und Saldo, auch keine auf `ZUSAMMENFUEHREN`;
  die Übernahme vervollständigt nur und löscht ihn danach. `KEINE_NEUEN_BUCHUNGEN` (PR-14) gilt nur noch, wenn er
  auch nichts vervollständigt.
- **Auswahl speichern:** je Datei (`kontoimport_dateiauswahl`), je Zeile nach Stelle im Auszug
  (`kontoimport_einzelauswahl`) und je nicht gefundener Buchung (`kontoimport_nicht_gefunden`), am Import. Eine neue
  Datei verwirft sie nicht; eine entfernte nimmt ihre mit.

## Folgen

- Jede Buchung zählt einmal, auch bei überlappenden Auszügen; die Übergangsregel nach Tagen entfällt.
- „Beide behalten“ bei einer Dublette, deren Datei einen Saldo hat, widerspricht dem Saldo; den Unterschied gleicht
  ein Ausgleich aus, der Kontostand bleibt richtig. Damit es bei überlappenden Auszügen einer bleibt, zählt die
  Saldenkette aus [0050](0050-salden-der-auszuege-als-kette.md) beim Rückwärtsrechnen die schon gesetzten Ausgleiche
  mit.
- Eine Buchung von Hand, deren Dublette auf „Beide behalten“ steht, gilt als behalten und steht nicht zusätzlich
  unter „nicht gefunden“ ([#352](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/352)): Jede Buchung von
  Hand bekommt in einem Import nur eine Frage. Beim nächsten Import ist sie eine Buchung von Hand wie andere.
- Die Übernahme ([#325](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/325)) nimmt dieselben Treffer und
  dieselbe Auswahl, statt neu zu entscheiden.
- Die Fälle stehen als Dateien in `src/test/resources/finanzen/vorschau`.
- Ein alter Auszug lässt sich noch einmal importieren, um Buchungen von vor V31 die Angaben der Bank zu geben, ohne
  dass Kontostand, Stand oder die Liste der Importe sich ändern: Ein Import, der nur vervollständigt, hätte keinen
  Zeitraum und stünde sonst als leerer Eintrag unter „Importe“. Löscht man später den Import, der die Buchung
  gebracht hat, gehen die vervollständigten Angaben mit ihr; ein anderer nimmt sie nicht zurück, sie stammen von
  derselben Bankbuchung. Führt ein Import nur Buchungen von Hand zusammen, lässt er sich jetzt übernehmen: Er bringt
  sie in einen Auszug.
- Regeln laufen beim Vervollständigen nicht; dafür gibt es später „Regeln neu anwenden“.
- PDF und CSV desselben Monats ergänzen sich, obwohl eine davon meist nur aus Dubletten besteht und ausgelassen ist:
  Die Buchungen bekommen z.&nbsp;B. das Mandat aus dem PDF der ING, das die CSV nicht nennt. Eine andere Rangfolge
  hätte dafür Saldo und Dubletten verschoben.
