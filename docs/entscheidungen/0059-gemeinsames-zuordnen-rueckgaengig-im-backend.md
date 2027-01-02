# 0059 Gemeinsames Zuordnen im Backend rückgängig machen

**Status:** angenommen, 2027-01-02, mit [#418](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/418)

## Kontext

Mehrere Buchungen eines Kontos lassen sich in einem Schritt einer Kategorie zuordnen oder offen machen, und direkt
danach lässt sich das rückgängig machen (AN-16,
[Spec Kategorien und Regeln](https://claude.ai/artifact/WYr71V65Gsi9KawSRRgtDr)). Das Zuordnen setzt für alle
Buchungen denselben Wert, mit Kategorie immer die Herkunft `VON_HAND`
([0058](0058-kategoriezuordnung-an-der-buchung-speichern.md)). Rückgängig muss je Buchung den alten Stand
wiederherstellen, auch eine offene Buchung und eine, die eine Regel zugeordnet hatte.

Schickte die SPA den alten Stand zurück, den ihr das Zuordnen geliefert hat, könnte sie jede Buchung als „durch eine
Regel zugeordnet“ ausgeben, und das Backend könnte das nicht prüfen. Mit den Regeln kommt zur Herkunft noch die Regel
selbst dazu, die die Buchung nennt (AN-13).

## Entscheidung

Das Backend ermittelt den alten Stand selbst und speichert ihn beim Zuordnen: je Buchung Kategorie und Herkunft von
vorher, mit den Regeln auch die Regel. Die Antwort nennt dafür eine ID der Zuordnung; zum Rückgängigmachen schickt die
SPA nur diese ID.

- Gespeichert wird nur die letzte Zuordnung je Konto. Jedes neue Zuordnen ersetzt sie, in derselben Transaktion; so
  braucht es keinen Job zum Aufräumen. Eine ersetzte oder unbekannte ID ergibt 404.
- Rückgängig stellt nur Buchungen wieder her, die noch die Kategorie aus dieser Zuordnung haben; eine inzwischen
  anders zugeordnete bleibt, wie sie ist, ebenso eine, deren alte Kategorie inzwischen gelöscht ist. Danach ist die
  Zuordnung verbraucht.
- Der gespeicherte Stand gehört zum Konto und wird mit ihm und seinen Buchungen gelöscht.

## Folgen

- Der Client kann keine Herkunft und keine Regel vorgeben; die Herkunft `REGEL` setzt weiter nur das Backend.
- Rückgängig geht nur für die letzte Zuordnung eines Kontos, nicht schrittweise für ältere. Das genügt „direkt danach“
  der Spec.
- Ohne Frist bleibt der Stand bis zum nächsten Zuordnen im Konto stehen. Er ist ein Zwischenstand und kommt nicht in
  den Datenexport.
- „Zuordnung zurücksetzen“ ([#421](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/421)) ist etwas anderes:
  Es wendet die Regeln neu an, statt einen alten Stand wiederherzustellen.
