# 0026 Passwortrichtlinie aus Keycloak

**Status:** angenommen, 2026-12-01 ([#79](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/79)),
ergänzt [0002](0002-anmeldung-ueber-backend.md)

## Kontext

Die Regeln für Passwörter stehen heute an drei Stellen: in der Passwortrichtlinie des Realms, als `@Size(min = 8)`
an der Registrierung im Backend und in `passwort-regeln.ts` in der SPA. Ändert sich die Richtlinie in Keycloak,
laufen Backend und SPA auseinander. Lehnt Keycloak ein Passwort ab, meldet das Backend pauschal
`REGISTRIERUNG_ABGELEHNT`, die SPA kann nicht sagen, welche Regel verletzt ist. Die Richtlinie ist Konfiguration
von Keycloak zur Laufzeit; in die OpenAPI (ADR [0025](0025-validierung-in-der-spa.md)) kann sie nicht.

## Entscheidung

Keycloak ist für die Passwortregeln maßgeblich. Backend und SPA übernehmen sie automatisch, soweit möglich.

- Das Backend liest die Richtlinie über die Admin-API, cacht sie und liefert sie über den öffentlichen Endpunkt
  `GET /api/nutzer/passwortrichtlinie` aus. Er liegt im Modul `nutzer`, weil ihn nicht nur die Registrierung
  braucht, sondern auch das spätere Ändern des Passworts.
- Das Backend prüft das Passwort nicht selbst; das eigene `@Size(min = 8)` entfällt.
- Lehnt Keycloak ein Passwort wegen der Richtlinie ab, antwortet das Backend mit `VALIDIERUNG` und einem
  Feldfehler an `passwort`, mit Code und Parametern der verletzten Regel.
- Die SPA baut ihre Prüfung aus dem Endpunkt statt aus fest eingetragenen Regeln. Regeln, die sie nicht vorab
  prüfen kann (z.&nbsp;B. Passwort-Historie, darf nicht den Nutzernamen enthalten), meldet nur das Backend nach dem
  Absenden.

## Folgen

- Eine Änderung der Richtlinie im Realm wirkt ohne Release in Backend und SPA.
- Der Service-Account des Backends braucht Leserechte auf die Realm-Einstellungen.
- Ist Keycloak nicht erreichbar, gibt es auch keine Richtlinie; der Endpunkt antwortet dann wie andere Aufrufe
  mit **503** `KEYCLOAK_NICHT_ERREICHBAR`, und eine Registrierung wäre ohnehin nicht möglich.
- Fehlt die Richtlinie oder darf das Backend sie nicht lesen, ist das ein Fehler der Umgebung: Endpunkt und
  Registrierung antworten mit **500** statt mit einer leeren Liste, sonst nähme Keycloak jedes Passwort an
  ([#212](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/212)).
- Umsetzung in [#193](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/193) und [#194](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/194) sowie
  [Frontend#197](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/197).
