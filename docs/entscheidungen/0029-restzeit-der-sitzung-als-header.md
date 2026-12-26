# 0029 Restzeit der Sitzung als Header, `/actuator` ohne Session

**Status:** angenommen, 2026-12-06 ([#217](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/217),
Frontend [#207](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/207)); Ausnahme für den Fortschritt des
Kontoimports in [0048](0048-fortschritt-des-kontoimports-abfragen.md)

## Kontext

Die SPA soll warnen, bevor eine Sitzung wegen Inaktivität abläuft, und sie auf Wunsch verlängern (WCAG 2.2.1). Dafür
braucht sie die Restzeit. Jeder Request, der die HTTP-Session holt (`getSession`, auch mit `false`), verlängert sie bei
Tomcat; das lässt sich weder in Tomcat noch in Spring je URL abschalten. Eine Abfrage der Restzeit kurz vor der
Warnung würde die Sitzung also selbst verlängern, zumal das Access Token dann abgelaufen ist und das Backend es bei
Keycloak erneuert (*SSO Session Idle* beginnt neu).

Aus demselben Grund hielt der Systemstatus, den die SPA alle 30 s mit Session-Cookie abfragt, jede Sitzung bis
*SSO Session Max* offen. Außer der Security-Kette holten auch Spring MVC (Flash-Attribute,
`ServletRequestHandledEvent`) und der anonyme Login (`WebAuthenticationDetails`) die Session.

## Entscheidung

- Die Restzeit kommt als Header `Sitzung-Rest` und `Sitzung-Max-Rest` (Sekunden) mit jeder Antwort unter `/api/**`,
  solange eine Session besteht. Einen Endpunkt nur zum Abfragen gibt es nicht.
- `POST /api/sitzung/verlaengern` erneuert die Tokens sofort; *SSO Session Max* bleibt bewusst fest.
- Jeder Request auf `/api/**` ist Aktivität. Die SPA macht keine `/api/**`-Abfragen ohne Zutun des Nutzers; mehrere
  Tabs stimmen sich im Browser ab (`BroadcastChannel`), nicht über das Backend.
- `/actuator/**` hat eine eigene Security-Kette ohne Session (stateless, anonym ohne Details), Spring MVC hat keine
  Flash-Attribute und veröffentlicht kein `ServletRequestHandledEvent`. Ein Test prüft, dass dort niemand
  `getSession` aufruft.
- *SSO Session Max* liest das Backend über die Admin API aus dem Realm (Rolle `view-realm`), bei Bedarf und
  zwischengespeichert, statt den Wert doppelt zu konfigurieren.

## Folgen

- Keine eigene Leerlaufzeit im Backend: Tomcat und Keycloak bleiben maßgeblich, die Header geben nur ihren Stand
  wieder.
- Ein Client, der im Hintergrund `/api/**` abfragt, hält die Sitzung offen; das ist eine Regel für die SPA, kein
  Schutz im Backend.
- Die Anmeldung braucht zusätzlich die Admin API (höchstens alle zehn Minuten); fehlt die Rolle `view-realm`, scheitert
  sie.
- Flash-Attribute (Weiterleitungen mit `RedirectAttributes`) stehen nicht zur Verfügung; die API leitet nie weiter.
