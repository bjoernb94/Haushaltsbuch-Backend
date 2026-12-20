# 0040 Mailversand über SMTP mit eigenen Textvorlagen

**Status:** angenommen, 2026-12-20 ([#308](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/308)); dass
Mails nur aus Text bestehen, ersetzt durch [0042](0042-mails-als-html.md)

## Kontext

Das Backend verschickt Mails selbst, in der Sprache des Kontos ([0036](0036-sprache-und-format-am-nutzer.md)): zuerst
den Datenexport ([#82](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/82)), später „Passwort vergessen“
([#1](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/1)), die Bestätigung der E-Mail-Adresse
([#52](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/52)) und Einladungen
([#15](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/15)). Jeder Betreiber hat einen anderen Anbieter.
Lokal und in Tests darf keine Mail bei Fremden ankommen.

## Entscheidung

- **SMTP über `spring-boot-starter-mail`**, keine API eines Anbieters: Das kann jeder Anbieter. Der Versand liegt in
  `shared.mail`, die Module rufen nur `Mailversand.senden` auf.
- **Reiner Text, eigene Vorlagen:** je Sprache eine Textdatei mit Betreff, Text und Platzhaltern. Für wenige kurze
  Mails lohnt weder HTML noch eine Template-Engine. Fehlt eine Sprache oder ein Wert, ist das ein Fehler, keine Mail
  in der falschen Sprache.
- **`Locale` statt `Sprache`:** `shared` kennt das Modul `nutzer` nicht; der Aufrufer gibt die Sprache mit.
- **Synchron und ohne Wiederholung:** `senden` kehrt zurück, wenn der Mailserver die Mail angenommen hat, oder
  scheitert nach kurzen Timeouts. Ob im Hintergrund verschickt und wiederholt wird, entscheidet der Aufrufer.
- **Fehler ohne Ursache:** Meldungen von Mailservern enthalten oft die Adresse. `MailNichtVersendetException` nennt
  nur die Typen der Ursachen und den SMTP-Code und hat keine `cause`.
- **Lokal Mailpit, keine Umleitung:** Mailpit nimmt alle Mails an und stellt keine zu, die Tests nutzen dasselbe Image.
  Eine Variable, die alle Mails an eine feste Adresse umleitet, gibt es nicht: Eine Testinstanz kann ebenfalls
  Mailpit nutzen, und falsch gesetzt verschluckte sie echte Mails.
- **prod:** Zugang und Absender sind Pflicht, STARTTLS auch. Abschaltbar ist nur die Pflicht zu STARTTLS, für eine
  Testinstanz mit Mailpit. TLS ab dem Verbindungsaufbau (Port 465) wird nicht unterstützt.
- **Kein Health-Check:** Er baute bei jedem Aufruf eine Verbindung auf, und ein Ausfall des Mailservers setzte
  `/actuator/health` auf `DOWN`, obwohl fast alles weiter funktioniert.

## Folgen

- Jeder Betreiber braucht vor dem Update einen SMTP-Zugang; ohne ihn startet das Backend nicht.
- Einen falschen Zugang oder einen Ausfall des Mailservers zeigt erst das Log der ersten gescheiterten Mail.
- Im Log fehlt der Stacktrace des Mailservers; für mehr braucht es das Log des Anbieters.
- Eine neue Sprache braucht alle Vorlagen in dieser Sprache (Test).
