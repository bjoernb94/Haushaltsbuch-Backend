# 0050 Salden der Auszüge als Kette prüfen

**Status:** angenommen, 2026-12-26 ([#323](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/323)); ergänzt
[0045](0045-kontostand-aus-bekanntem-kontostand.md) um Auszüge und Ausgleiche; die Übergangsregel bei Überschneidung
ersetzt durch [0051](0051-dubletten-beim-kontoimport.md)

## Kontext

[0045](0045-kontostand-aus-bekanntem-kontostand.md) rechnet den Anfangsbestand aus einem bekannten Kontostand zurück.
Mit der Import-Vorschau kommen viele Salden dazu: Anfangs- und Endsaldo je Auszug, oft nicht lückenlos, manchmal
überlappend (CSV und PDF desselben Monats), bei CSV oft gar keiner. Fehlt ein Saldo, fragt die Vorschau nach dem
Kontostand (KS-3, KS-13). Ausgleiche (KS-5, KS-13, KS-16) entstehen dort, wo zwei Salden nicht zu den Buchungen
dazwischen passen. Sortiert man alle Salden nur nach Tag, gleichen sich bei überlappenden Auszügen mehrere Ausgleiche
gegenseitig aus, und keiner sagt, welche Datei nicht passt.

## Entscheidung

- **Kette nach Auszügen:** `finanzen.berechnung.Kontoberechnung` geht die Auszüge nach Beginn und Ende durch, der
  bekannte Kontostand zählt wie ein Auszug ohne Zeitraum. Jeder Saldo wird mit dem Stand an seinem Tag verglichen:
  dem Saldo davor plus den Buchungen aus Auszügen dazwischen. Liegt der Tag vor dem bisher geprüften (Überschneidung),
  wird rückwärts gerechnet. Den Unterschied gleicht ein Ausgleich aus, der beim Lesen berechnet und nie gespeichert
  wird, wie der Anfangsbestand.
- **Wohin ein Ausgleich gehört:** an den letzten Tag eines fehlenden Zeitraums dazwischen; sonst bei einem
  eingegebenen Saldo an den Tag vor der Datei, sonst an den letzten Tag ohne Auszug. Gibt es keinen, passt die Datei
  nicht zu ihren Buchungen, und er steht am Tag des Saldos (`UNVOLLSTAENDIGER_AUSZUG`).
- **Eingegebener Kontostand als Endsaldo:** Was der Nutzer in der Vorschau eingibt oder bestätigt, wird der Endsaldo
  der neuesten Datei, mit dem Vermerk „eingegeben“ (gespeichert mit der Übernahme,
  [#325](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/325)). Bis dahin liegt die Antwort am Import. Ein
  Saldo aus einem Auszug am selben Tag oder später ersetzt einen eingegebenen (KS-12); ein früherer nicht, sonst
  verlöre ein neuerer eingegebener Kontostand seine Wirkung.
- **Fehlende Zeiträume:** Nennen beide Auszüge an einer Lücke einen Saldo, fehlen deren Tage genau dann, wenn die
  Salden abweichen. Sonst lässt sich nichts berechnen (KS-8), und es fehlen die ganzen leeren Kalendermonate dazwischen
  (KS-14).
- **Vorschau ohne Speichern:** `finanzen.kontoimport.vorschau.Vorschauberechnung` rechnet das Konto einmal mit und
  einmal ohne die Dateien des Imports, ohne Spring; ergänzt ist, was sich dabei ändert.

## Folgen

- Bei überlappenden Auszügen gibt es höchstens einen Ausgleich je abweichendem Saldo, und er nennt die Datei.
- Bis zu den Dubletten ([#324](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/324)) zählt bei
  Überschneidung jede Buchung aus der Datei, die früher beginnt; Tage, die schon ein Auszug des Kontos abdeckt, bringen
  keine neuen Buchungen.
- Die Fälle stehen als Dateien in `src/test/resources/finanzen/berechnung` und `src/test/resources/finanzen/vorschau`.
- Die Liste der Buchungen zeigt Ausgleiche erst, wenn #325 Auszüge übernimmt; die Berechnung dafür ist dieselbe.
