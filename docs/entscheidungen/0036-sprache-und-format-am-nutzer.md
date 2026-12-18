# 0036 Sprache und Format am Nutzer

**Status:** angenommen, 2026-12-18 ([#300](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/300),
Frontend [#315](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/315))

## Kontext

Die SPA gibt es auf Deutsch und Englisch. Sprache und Format (Datum, Zahlen, Beträge) wählt jede Person für sich, sie
gehören also zum Konto und nicht zum Haushalt. Sie müssen über Geräte hinweg gelten, und das Backend braucht die
Sprache selbst: Mails wie „Passwort vergessen“ ([#1](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/1)) und
die Bestätigung der E-Mail-Adresse ([#52](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/52)) verschickt
das Backend selbst, nicht Keycloak. Später kommt womöglich eine iOS-App dazu, die Sprache und Format normalerweise aus
den Einstellungen des Geräts nimmt.

## Entscheidung

- **Datenbank als einzige Quelle:** Sprache und Format stehen als Spalten `sprache` und `format` in `nutzer`.
  Keycloak bekommt die Sprache nicht (kein Attribut `locale`), weil Keycloak keine Mails mehr schickt; so gibt es
  nichts abzugleichen.
- **Werte:** BCP-47-Tags, die `Intl` im Browser und `Locale` in Swift direkt verstehen: Sprache `de`, `en`, Format
  `de-DE`, `en-GB`, `en-US`. Im Code die Enums `nutzer.konto.Sprache` und `nutzer.konto.Format`, in der API ihre Tags
  (`@JsonValue`), in der Datenbank wie alle Enums der Name der Konstante (`DE`, `DE_DE`). So braucht die Datenbank
  keinen eigenen Konverter; dafür steht dort ein anderer Wert als in der API. In Anfragen ist der Wert ein `String`
  mit `@ErlaubteSprache` bzw. `@ErlaubtesFormat`, wie die Währung (ADR 0030), damit ein unbekannter Wert ein
  Feldfehler wird.
- **Vorschlag an die Clients:** Das Konto schlägt Sprache und Format vor. Die Web-App übernimmt beides; eine spätere
  iOS-App folgt den Systemeinstellungen und nutzt das Konto nur für Mails und Push.
- **Das Backend wertet das Format nie aus:** kein Parsen nach Format, keine formatierten Texte in Antworten. Die API
  bleibt bei ISO-Datum und kanonischen Zahlen.
- **Mails und Push:** Mails verschickt das Backend in der Sprache des Kontos, mit Vorlagen je Sprache. Das
  widerspricht nicht ADR [0007](0007-fehler-als-problemdetail-mit-code.md): Die regelt Fehler der API, deren Texte
  weiter die Clients bilden. Push kommt später über `loc-key`/`loc-args` von APNs, also ohne Text im Backend.
- **Ändern:** je Teil ein `PUT` mit `version` wie beim Haushalt (ADR [0034](0034-haushalt-als-eine-ressource.md)), denn
  dieselbe Person kann auf zwei Geräten gleichzeitig ändern.

## Folgen

- `nutzer` bekommt `version`, `sprache` und `format`; bestehende Konten bekommen `DE` und `DE_DE`.
- Die Registrierung verlangt `sprache` und `format`; ein älteres Frontend kann sich nach dem Update des Backends nicht
  mehr registrieren, bis es ebenfalls aktualisiert ist (Backend zuerst, wie immer).
- `GET /api/nutzer/ich` liest jetzt auch die Datenbank, nicht mehr nur das Token.
- Eine neue Sprache oder ein neues Format braucht einen Wert im Enum und in der Prüfregel (Test), keine Migration;
  die Clients brauchen ihre Übersetzungen bzw. nichts (`Intl`).
