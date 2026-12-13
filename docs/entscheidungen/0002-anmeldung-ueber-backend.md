# 0002 Anmeldung über das Backend mit Password Grant

**Status:** angenommen, 2026-10-30; ergänzt 2026-12-13 um die Sessions in der Datenbank
([#5](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/5))

## Kontext

Die SPA soll ein eigenes Login- und Registrierungsformular im eigenen Design haben, ohne
Weiterleitung auf die Seiten von Keycloak. Tokens sollen nicht im Browser liegen.

## Entscheidung

Die SPA schickt E-Mail und Passwort an `POST /api/anmeldung`. Das Backend holt die Tokens per
Password Grant (*Direct access grants*) bei Keycloak, legt eine HTTP-Session an und speichert dort
das Refresh Token; die SPA erhält nur das Session-Cookie (Backend for Frontend). Kein
`oauth2Login`, keine Weiterleitung. Konten legt das Backend über die Keycloak Admin API an.

## Folgen

- Das Backend sieht Passwörter; Verbindungen zu Keycloak müssen in prod über HTTPS laufen.
- Schutz gegen Durchprobieren über die Brute-Force-Erkennung von Keycloak, später zusätzlich je
  IP-Adresse ([#6](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/6)).
- Session-Cookie braucht CSRF-Schutz (`XSRF-TOKEN`), und die SPA muss das Backend über denselben
  Origin erreichen.
- Der Password Grant ist in OAuth 2.1 nicht mehr vorgesehen; Funktionen, die Keycloak nur über
  seine Seiten anbietet (Pflichtschritte, „Passwort vergessen“), muss das Backend selbst abbilden
  ([#1](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/1)).
- Sitzungen liegen in der Datenbank, siehe [Ergänzung: Sessions in der Datenbank](#ergänzung-sessions-in-der-datenbank).

## Ergänzung: Sessions in der Datenbank

**Kontext:** Bis v0.2 lagen die Sessions samt Refresh Token im Speicher des Backends. Jedes Update meldete alle
Nutzer ab, und mehrere Instanzen hätten sich keine Sessions geteilt.

**Entscheidung:**

- Spring Session JDBC in der vorhandenen PostgreSQL statt Redis: kein weiterer Dienst im Betrieb, und die Last
  (ein Schreibzugriff je Request mit Session) ist für einen Haushalt gering. Die Tabellen `spring_session*` legt
  Flyway an (Modul `anmeldung`), nicht Spring Session selbst.
- Die Attribute bleiben Java-serialisiert. Lässt sich ein Attribut nach einem Update nicht mehr lesen (z.&nbsp;B. eine
  neue `serialVersionUID` im SecurityContext von Spring Security), fehlt es: Die Session gilt als abgemeldet (401), statt
  dass jeder Request mit dem alten Cookie 500 liefert. JSON mit den Jackson-Modulen von Spring Security hätte mehr
  Updates überstanden, braucht aber eigene Konfiguration für jeden Typ in der Session.
- Spring Session nutzt eigene JDBC-Transaktionen, nicht die von JPA: Hibernate fragt beim Öffnen den
  `HaushaltTenantResolver`, der dafür die Session lädt.
- Cookie `SESSION` (Standard von Spring Session, `HttpOnly`, `SameSite=Lax`); Timeout 30 Minuten wie *SSO Session
  Idle*.

**Folgen:**

- Neustarts und Updates melden niemanden mehr ab, außer ein Update von Spring Security macht die gespeicherten
  Sessions unlesbar. Beim Umstieg auf Spring Session war jeder einmal abgemeldet.
- Jeder Request lädt seine Session selbst aus der Datenbank. Parallele Requests derselben Session können das Token
  daher beide erneuern; harmlos, solange der Realm Refresh Tokens nicht rotiert (*Revoke Refresh Token* aus).
- [ADR 0029](0029-restzeit-der-sitzung-als-header.md) gilt weiter: Jedes `getSession` verlängert die Session nun in
  Spring Session statt in Tomcat; `/actuator/**` fasst sie weiterhin nicht an.
