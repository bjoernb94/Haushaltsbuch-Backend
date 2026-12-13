# 0032 Registrierung in zwei Schritten, Nutzer ohne Haushalt

**Status:** angenommen, 2026-12-11 ([#223](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/223),
Frontend [#218](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/218)); ersetzt in
[0004](0004-fachdaten-gehoeren-dem-haushalt.md) das Anlegen des Haushalts bei der Registrierung; woran die SPA
Schritt 2 erkennt, ersetzt durch [0034](0034-haushalt-als-eine-ressource.md)

## Kontext

Bisher legte die Registrierung in einer Transaktion den Nutzer und seinen Haushalt mit den gewählten Komponenten an
([0004](0004-fachdaten-gehoeren-dem-haushalt.md)). Mit der Währung je Haushalt ([0030](0030-waehrung-je-haushalt.md))
wird das Formular länger; das Design trennt deshalb Konto („Registrierung“) und Haushalt („Haushalt einrichten“,
Schritt 2). Bricht der Nutzer nach Schritt 1 ab oder meldet sich dort ab, hat er ein Konto ohne Haushalt. Die
Anmeldung wies solche Konten bisher mit `KONTO_UNVOLLSTAENDIG` ab, weil ein Konto ohne Haushalt nur nach Fehlern
vorkam.

## Entscheidung

- `POST /api/registrierung` legt nur das Konto in Keycloak und den Nutzer an und meldet an.
  `POST /api/haushalt` (Modul `haushalt`) legt danach den Haushalt des angemeldeten Nutzers mit Währung und
  Komponenten an; hat er schon einen, 409 `KONFLIKT`.
- Ein Nutzer ohne Haushalt ist ein gültiger Zwischenzustand. Die Anmeldung prüft deshalb, ob es den Nutzer im Backend
  gibt (`shared.security.NutzerAbfrage`, implementiert in `nutzer`), nicht mehr, ob er einen Haushalt hat.
  `KONTO_UNVOLLSTAENDIG` bleibt für Konten, die nur in Keycloak existieren.
- Ohne Haushalt liefern `GET`/`PUT /api/nutzer/ich/komponenten` 404 mit eigenem Code `KEIN_HAUSHALT`; daran erkennt
  die SPA, dass sie Schritt 2 zeigt. Fachbereiche bleiben 403 `KEIN_ZUGRIFF` (keine Komponenten), Fachdaten sind über
  `HaushaltKontext.KEIN_HAUSHALT` ohnehin leer.

## Folgen

- Beim nächsten Login geht es in Schritt 2 weiter, ohne Zutun des Supports.
- Konten, die nach Schritt 1 nie weitermachen, bleiben liegen (Nutzer ohne Haushalt, ohne Fachdaten). Sie aufzuräumen
  oder in Schritt 2 zu löschen ist nicht Teil davon; Konto löschen funktioniert auch ohne Haushalt.
- Ein `@ModuleTest` ohne das Modul `nutzer` braucht einen Mock für `NutzerAbfrage` (steht in `ModuleTest`).
