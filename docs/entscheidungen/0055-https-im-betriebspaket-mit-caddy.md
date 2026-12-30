# 0055 HTTPS im Betriebspaket mit Caddy

**Status:** angenommen, 2026-12-30 ([#17](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/17),
[#7](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/7))

## Kontext

Das Betriebspaket lief bis v0.3.1 nur über HTTP: Session-Cookie und Passwörter gingen unverschlüsselt durchs Netz,
seit dem Kontoimport auch Kontoauszüge. Die Anmeldung braucht SPA und `/api` unter derselben Origin (keine CORS),
also einen Reverse Proxy vor dem nginx des Frontends. Betrieben wird das Paket meist im Heimnetz, oft ohne eigene
Domain; eine native App ist geplant.

## Entscheidung

- **Caddy im Paket**, nicht nur eine Anleitung für den eigenen Proxy: Wer das Paket startet, hat HTTPS ohne weitere
  Software. Caddy holt und erneuert Zertifikate selbst und braucht dafür nur ein kurzes Caddyfile.
- **Immer HTTPS, auch im Heimnetz.** Im Profil `prod` tragen `SESSION` und `XSRF-TOKEN` fest `Secure`; über HTTP
  geht die Anmeldung nicht mehr.
- **Zwei Arten im Paket** über `HAUSHALTSBUCH_TLS`: eine E-Mail-Adresse für Let's Encrypt (öffentliche Domain) oder
  `internal` (eigene Zertifizierungsstelle von Caddy, ohne Domain; jedes Gerät braucht das Root-Zertifikat). Eine
  eigene Domain nur im Heimnetz (DNS-Prüfung) steht nur in der Doku, sie braucht ein Image mit Plugin je
  DNS-Anbieter.
- **Ohne TLS im internen Netz:** Frontend, Backend, Keycloak und PostgreSQL sprechen im Compose-Netz per HTTP
  miteinander, auch das Backend mit Keycloak. Der Verkehr verlässt den Rechner nicht; TLS dort hieße eigene
  Zertifikate und ein Truststore im Backend. Läuft Keycloak woanders, gehört die Verbindung auf HTTPS.
- **Weiterleitungs-Header** wertet das Backend aus (`server.forward-headers-strategy: native`), nur aus dem internen
  Netz. Caddy setzt sie, das nginx des Frontends reicht sie durch.

## Folgen

- Ein Container mehr im Paket (`caddy`), mit eigenem Volume für Zertifikate und Zertifizierungsstelle; geht es
  verloren, brauchen die Geräte bei `internal` das neue Root-Zertifikat.
- Rootless Podman öffnet Ports unter 1024 erst nach einer Einstellung im System; sonst andere Ports.
- Für die native App ist eine echte Domain der bessere Weg: Android-Apps vertrauen selbst installierten
  Zertifikaten nur, wenn die App es erlaubt.
- Bestehende Instanzen brauchen beim Update auf v0.4.0 die neuen Angaben in `.env`, und der Realm die Einstellungen
  von Hand (docs/betrieb.md, „Realm absichern nachtragen“).
