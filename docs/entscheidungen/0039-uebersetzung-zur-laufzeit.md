# 0039 Übersetzung zur Laufzeit mit Transloco

**Status:** angenommen, 2026-12-18 ([Frontend #317](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/317),
Teil von [Frontend #315](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/315))

## Kontext

Die SPA gibt es künftig auf Deutsch und Englisch; die Sprache wählt jede Person selbst und kann sie jederzeit
ändern ([0036](0036-sprache-und-format-am-nutzer.md)). Der Wechsel soll sofort gelten, ohne Neuladen: Der Fokus
bleibt auf der Auswahl, offene Eingaben bleiben. Weitere Sprachen sollen ohne Umbau dazukommen können. Später kommt
womöglich eine iOS-App, die gemeinsame Texte (Fehler nach `code`, Enums, Benachrichtigungen) übernehmen könnte.

Das Start-Bundle der SPA hat ein Budget von 500 kB (Warnung); die Texte des Backends gibt es nicht, es liefert nur
Codes ([0007](0007-fehler-als-problemdetail-mit-code.md)).

## Entscheidung

- **Transloco statt `@angular/localize`:** `@angular/localize` baut je Sprache eine eigene App; ein Wechsel hieße
  Neuladen, dazu eine Route je Sprache in nginx. Transloco übersetzt zur Laufzeit.
- **Transloco statt einer eigenen Lösung:** Nachladen, Cache, Werkzeuge und ein verbreitetes Format für Übersetzer
  gibt es fertig. Transloco ist keine UI-Bibliothek, [0016](0016-oberflaeche-ohne-ui-bibliothek.md) bleibt
  unberührt.
- **Quellformat:** je Sprache eine JSON-Datei mit Nachrichten in ICU-Syntax (`{name}`, `plural`, `select`). ICU
  verstehen auch Werkzeuge außerhalb von Angular; ein Generator nach `.xcstrings` entsteht erst, wenn die iOS-App
  kommt. Deutsch ist die Quellsprache.
- **ICU mit `intl-messageformat`** (FormatJS) statt `@messageformat/core` (`transloco-messageformat`): Das
  offizielle Plugin brächte rund 70 kB ins Start-Bundle (Pluralregeln aller Sprachen, Formate für Zahl und Datum,
  CommonJS), `intl-messageformat` rund 35 kB, mit den Pluralregeln des Browsers (`Intl.PluralRules`) für jede
  Sprache. Ein eigener ICU-Parser wäre kleiner, aber eigener Code, den sonst niemand nutzt.
- **Laden:** Die Quellsprache liegt im Start-Bundle, jede andere lädt beim Wechsel per `import()` als Datei mit Hash
  im Namen. Keine eigene Route in nginx, keine veralteten Texte nach einem Update, keine Anfrage unter `/api`
  ([0029](0029-restzeit-der-sitzung-als-header.md)).
- **Typsichere Schlüssel:** Der Typ aller Schlüssel kommt aus der Datei der Quellsprache. Komponenten nutzen eine
  eigene Pipe bzw. Funktion, die nur diesen Typ annimmt, nicht Pipe oder Direktive von Transloco (die nähmen jeden
  String); ein Tippfehler bricht so den Build. Transloco steckt nur in `core/sprache`.
- **Regeln für Texte:**
  - Schlüssel nach Bedeutung, nicht nach Ort (`fehler.KONFLIKT`, nicht `vertragFormular.box3`).
  - Was auch andere Clients brauchen (Fehler nach `code`, Enums, Benachrichtigungen), steht unter `gemeinsam.*`.
  - Kein HTML in Texten, nur benannte Platzhalter.
  - Zahlen, Beträge und Datum stehen nicht als ICU-Format im Text, sondern kommen fertig formatiert in den
    Platzhalter: Ihr Format folgt der Einstellung „Format“, nicht der Sprache
    ([0036](0036-sprache-und-format-am-nutzer.md)).
- **Prüfung:** Lint prüft, dass jede Sprache jeden Schlüssel hat, mit denselben Platzhaltern, gültigem ICU, ohne
  HTML und ohne Formate.

## Folgen

- Ein Sprachwechsel lädt höchstens eine kleine Datei und zeichnet die Oberfläche neu, ohne Neuladen.
- Das Start-Bundle wächst um rund 55 kB (Transloco und `intl-messageformat`).
- Texte stehen nicht mehr im Template, sondern als Schlüssel; neue und geänderte Texte kommen in alle Sprachen
  zugleich. Der Bestand zieht schrittweise um.
- Eine neue Sprache braucht ihre Datei und einen Eintrag in der Liste der Sprachen, keinen Code und keine Route.
- Ein Teil von ICU, den die Regeln ausschließen (z. B. `{n, number}`), braucht eine neue Entscheidung, auch wenn die
  Bibliothek ihn kann.
