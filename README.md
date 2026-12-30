# Haushaltsbuch-Backend

Haushaltsbuch ist eine selbst gehostete Webanwendung, in der ein Haushalt seine Finanzen gemeinsam verwaltet:
Ein- und Ausgaben, Verträge, Strom, Gas und Wasser sowie Geldanlagen. Fertig ist bisher der Bereich
Verträge (Preise und Preisänderungen, Anteile, Einmalkosten, Kündigungsfristen und Prognose der Kosten);
die anderen Bereiche sind geplant. Gedacht ist sie vorerst für das Heimnetz, der Betrieb im Internet folgt
mit v1.0.0.

Dieses Repo enthält das Backend: einen modularen Monolithen auf Basis von Spring Boot, mit PostgreSQL als
Datenbank und Keycloak als Identity Provider. Die Oberfläche ist eine Angular-SPA im Repo
[Haushaltsbuch-Frontend](https://github.com/bjoernb94/Haushaltsbuch-Frontend); sie spricht nur mit dem Backend
([API](docs/api.md)), das auch die Anmeldung bei Keycloak übernimmt. Wer die Anwendung betreiben möchte,
findet unter [Betrieb per Compose](docs/betrieb.md#betrieb-per-compose), wie sie mit allen Diensten aus den
veröffentlichten Images startet.

## Voraussetzungen

- JDK 25
- Docker oder Podman inkl. Docker Compose (`docker compose` oder `docker-compose`)
- Maven muss nicht installiert sein, der Maven Wrapper (`./mvnw`) ist enthalten.

### Hinweis für Podman

Testcontainers und der Docker Compose Support erwarten eine Docker-kompatible API; finden sie keine, scheitern die
Tests mit „Could not find a valid Docker environment“. Bei Podman den Socket aktivieren und `DOCKER_HOST` setzen:

```bash
systemctl --user enable --now podman.socket
export DOCKER_HOST=unix://$XDG_RUNTIME_DIR/podman/podman.sock
```

IntelliJ erbt die Umgebung der Shell nicht. Damit Tests auch dort laufen, den Socket zusätzlich in
`~/.testcontainers.properties` eintragen (die Run Configurations setzen `DOCKER_HOST` nicht):

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Unter macOS läuft Podman in einer VM (`podman machine`). Dort einmalig `sudo podman-mac-helper install`
ausführen, dann zeigt `/var/run/docker.sock` auf die VM und Testcontainers findet sie von selbst;
`DOCKER_HOST` dort nicht setzen.

Falls der Ryuk-Container von Testcontainers unter rootless Podman nicht startet,
zusätzlich `TESTCONTAINERS_RYUK_DISABLED=true` setzen. Das Image (`./mvnw spring-boot:build-image`) baut
unter rootless Podman nur mit `-Dimage.podman=true`; dann bekommen die Buildpacks den Socket aus `DOCKER_HOST`.

## Starten

```bash
./mvnw spring-boot:run
```

Ohne gesetztes Profil läuft die Anwendung im Profil `dev` gegen eine lokal laufende
PostgreSQL-Instanz auf `localhost:5432` und Keycloak auf `localhost:8180` (Zugangsdaten und
Defaults siehe [Konfiguration](docs/betrieb.md#konfiguration)). Backend: http://localhost:8080, Swagger UI unter
`/swagger-ui.html`.

Keycloak ist immer angebunden, auch lokal; eine offene Konfiguration ohne Anmeldung gibt es
nicht. Das Backend startet auch ohne laufenden Keycloak, Anmeldung und Registrierung schlagen
dann aber fehl, und der [Systemstatus](docs/betrieb.md#systemstatus) meldet `keycloak` als `DOWN`.

### Lokal mit Keycloak

1. PostgreSQL, Keycloak und Mailpit starten: Run Configuration „Umgebung starten“ oder `podman compose up -d` (siehe
   [Docker Compose](docs/betrieb.md#docker-compose)). Der Realm wird beim ersten Start automatisch eingerichtet,
   siehe [Keycloak einrichten](docs/betrieb.md#keycloak-einrichten).
2. Backend starten: `./mvnw spring-boot:run`. Das Client-Secret ist in dev mit dem Realm-Import
   abgestimmt (`dev-secret`) und muss nicht gesetzt werden.
3. Konto über `POST /api/registrierung` anlegen (siehe [Registrierung](docs/api.md#registrierung)), danach
   Anmeldung testen, z.&nbsp;B. mit curl (CSRF-Token aus dem Cookie holen, dann anmelden). Bis der Haushalt
   eingerichtet ist ([`POST /api/haushalt`](docs/api.md#haushalt-einrichten)), liefert `GET /api/haushalt` 404
   `KEIN_HAUSHALT`:

   ```bash
   curl -s -c /tmp/kc.txt http://localhost:8080/actuator/health >/dev/null
   XSRF=$(awk '/XSRF-TOKEN/{print $7}' /tmp/kc.txt)
   curl -i -b /tmp/kc.txt -c /tmp/kc.txt -H "X-XSRF-TOKEN: $XSRF" -H 'Content-Type: application/json' \
     -d '{"email":"max@example.org","passwort":"Geheim123!"}' http://localhost:8080/api/anmeldung
   curl -b /tmp/kc.txt http://localhost:8080/api/haushalt
   ```

Testkonten mit Verträgen für alle fachlichen Zustände legt `python3 scripts/testdaten.py` an, siehe
[Testkonten](docs/entwicklung.md#testkonten).

Build und Tests: `./mvnw verify` (braucht eine Container-Umgebung für Testcontainers), Details
unter [Build und Tests](docs/entwicklung.md#build-und-tests).

## Veröffentlichen

Dieser Abschnitt gilt für Backend und Frontend; die README des Frontends nennt nur, was dort anders ist.
Ein Release entsteht aus einem Tag `v<version>` auf `main`, nicht von Hand
([ADR 0015](docs/entscheidungen/0015-release-prozess.md)). Der Workflow `.github/workflows/release.yml` des
jeweiligen Repos

- prüft, dass der Tag zur Version im Repo passt (Backend `pom.xml`, Frontend `package.json`),
- verlangt einen offenen Milestone mit genau dem Namen des Tags ohne offene Issues, auch für Bugfix-Releases wie
  `v0.1.1`; sonst bricht er ab und nennt die offenen Issues,
- baut und testet wie die CI (`build.yml`), baut das Image und scannt es auf bekannte Schwachstellen (bricht bei
  `HIGH` oder `CRITICAL` mit Fix ab, siehe [Schwachstellen im Image](docs/entwicklung.md#schwachstellen-im-image)),
- veröffentlicht es als `ghcr.io/bjoernb94/haushaltsbuch-backend` bzw. `…/haushaltsbuch-frontend`,
- legt das GitHub Release mit generierten Notes an (gruppiert nach den Labels der Pull Requests, siehe
  `.github/release.yml` und [Arbeitsweise mit Git](docs/entwicklung.md#arbeitsweise-mit-git)) und schließt den
  Milestone.

Backend und Frontend zählen gleich hoch und erscheinen zusammen in einer Version. Solange die Hauptversion 0 ist,
ist jedes Release eine Vorabversion (Pre-release) und das Image bekommt nur die Tags `0.2.0` und `0.2`; ab 1.0 kommt
`latest` dazu. Die Images sind öffentlich und nur für amd64.

1. Milestone `v0.2.0` in beiden Repos; alle Issues darin sind geschlossen oder verschoben.
2. Version in beiden Repos per Pull Request anheben: im Backend `<version>` in der `pom.xml` und die beiden
   Image-Versionen in `betrieb/compose.yaml`, im Frontend wie in dessen README beschrieben.
3. Backend zuerst: nach dem Merge auf `main` taggen, `git tag v0.2.0 && git push origin v0.2.0`, und warten, bis
   das Release grün ist.
4. Danach das Frontend genauso taggen. Erst dann gibt es das Frontend-Image, das `betrieb/compose.yaml` am
   Backend-Release startet; bis dahin ist das Betriebspaket dieser Version nicht lauffähig.
5. Braucht eine bestehende Instanz beim Update einen Schritt von Hand (z.&nbsp;B. in Keycloak), ihn in die
   Release Notes des Backends eintragen (`gh release edit v0.2.0 --notes-file …`); die allgemeinen Schritte stehen
   unter [Update](docs/betrieb.md#update).

### Besonderheiten des Backends

Der Release-Workflow prüft zusätzlich, dass `betrieb/compose.yaml` Backend und Frontend in der Version des Tags
startet. Am Release hängen `docs/openapi.json` und das Paket für den Betrieb per Compose
([Betrieb per Compose](docs/betrieb.md#betrieb-per-compose)).

## Dokumentation

| Datei                                                  | Inhalt                                                                         |
|--------------------------------------------------------|--------------------------------------------------------------------------------|
| [`docs/architektur.md`](docs/architektur.md)           | Überblick: Dienste, Module mit erzeugtem Diagramm, Datenhaltung, Anmeldung     |
| [`docs/api.md`](docs/api.md)                           | API für die SPA: Anmeldung, Endpunkte, Fehlercodes, Geldbeträge, Fachendpunkte |
| [`docs/api/`](docs/api/vertraege.md)                   | API je Fachmodul, z.&nbsp;B. Verträge                                          |
| [`docs/entwicklung.md`](docs/entwicklung.md)           | Konventionen: Module, Fachdaten, Trennung der Haushalte, Datenbank, Tests, Git |
| [`docs/glossar.md`](docs/glossar.md)                   | Fachbegriffe mit ihren Namen in Code, API und Datenbank                        |
| [`docs/betrieb.md`](docs/betrieb.md)                   | Docker Compose, Betrieb per Compose, Keycloak, Konfiguration, personenbezogene Daten und Secrets, prod, Systemstatus, Fehlerbilder |
| [`docs/entscheidungen/`](docs/entscheidungen/README.md) | Architekturentscheidungen mit Begründung, auch die des Frontends               |
| [`docs/openapi.json`](docs/openapi.json)               | von `OpenApiExportTests` erzeugte OpenAPI-Beschreibung der API                 |
| [`docs/module/`](docs/module)                          | von `ModularityTests` erzeugte Modul-Dokumentation (PlantUML, AsciiDoc)        |
| [`docs/datenmodell.md`](docs/datenmodell.md)           | von `DatenmodellExportTests` aus dem Schema erzeugtes Datenmodell (ER-Diagramm) |

Die Dokumentation liegt nur in den Repos, ein Wiki gibt es nicht: So wird sie im selben Pull Request wie der
Code geändert und geprüft und passt zu jedem Release-Tag ([ADR 0021](docs/entscheidungen/0021-doku-im-repo.md)).
Oberfläche, Image und `instanz.json` beschreibt das Frontend; welche Datei was enthält, steht in seiner
[README unter „Dokumentation“](https://github.com/bjoernb94/Haushaltsbuch-Frontend#dokumentation).

## Projektstruktur

Paketiert nach fachlichen Themen; jedes direkte Unterpaket von `de.bochmann.haushaltsbuch` ist ein
Spring-Modulith-Modul. Überblick mit Diagrammen: [Architektur](docs/architektur.md).

Weitere Dateien:

- `compose.yaml`: PostgreSQL, Keycloak und Mailpit für die lokale Entwicklung
- `betrieb/compose.yaml`: Backend, Frontend, PostgreSQL, Keycloak, Caddy und Sicherung für den Betrieb, siehe
  [Betrieb per Compose](docs/betrieb.md#betrieb-per-compose)
- `betrieb/caddy/Caddyfile`: Reverse Proxy mit TLS, siehe [HTTPS](docs/betrieb.md#https)
- `betrieb/sicherung/sicherung.sh`: tägliche Sicherung der Datenbanken, siehe [Sicherung](docs/betrieb.md#sicherung)
- `docker/keycloak/import/`: Realm `haushaltsbuch` für den Import beim Start von Keycloak
- `docker/postgres/init/`: Init-Skript, das die Keycloak-Datenbank anlegt
- `docs/`: Dokumentation, siehe [oben](#dokumentation)
- `scripts/testdaten.py`: legt lokale Testkonten an, siehe [Testkonten](docs/entwicklung.md#testkonten)
- `betrieb/update.sh`: Update einer Instanz aus dem Paket, siehe [Update](docs/betrieb.md#update)
- `scripts/betrieb-paket.sh`: packt das Paket für den Betrieb per Compose, das am Release hängt
- `scripts/ticket-starten.sh`, `alles-pruefen.sh`, `pr-anlegen.sh`, `ci-fehler.sh`: Ablauf eines Tickets, siehe
  [Skripte für den Ablauf](docs/entwicklung.md#skripte-für-den-ablauf)
- `.editorconfig`: Formatierungsregeln, siehe [Formatierung](docs/entwicklung.md#formatierung)
- `.run/`: gemeinsame IntelliJ Run Configurations, siehe
  [IntelliJ Run Configurations](docs/entwicklung.md#intellij-run-configurations)
- `.github/workflows/build.yml`: Build und Tests in GitHub Actions
- `.github/workflows/release.yml`: der Release-Workflow, siehe [Veröffentlichen](#veröffentlichen)
- `.github/workflows/schwachstellen.yml`, `.github/actions/image-scannen/`, `.trivyignore`: Scan der Images mit
  Trivy, siehe [Schwachstellen im Image](docs/entwicklung.md#schwachstellen-im-image)
- `.github/release.yml`: kein Workflow, sondern die Gruppen der generierten Release Notes nach den Labels
  der Pull Requests
- `.github/dependabot.yml`: Updates der Abhängigkeiten per Pull Request (Maven und Images wöchentlich, GitHub
  Actions monatlich)
- `.github/ISSUE_TEMPLATE/`, `.github/pull_request_template.md`: Vorlagen für Issues und Pull Requests, siehe
  [Arbeitsweise mit Git](docs/entwicklung.md#arbeitsweise-mit-git)

## Offene Aufgaben

Geplante Erweiterungen und bekannte Lücken (z.&nbsp;B. „Passwort vergessen“, Profilbereich,
Keycloak für prod) werden als [GitHub Issues](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues)
gepflegt und sind Meilensteinen zugeordnet.

## Lizenz

Copyright © 2026 Björn Bochmann. Veröffentlicht unter der
[GNU Affero General Public License v3.0](LICENSE) oder einer späteren Version (`AGPL-3.0-or-later`).
Wer das Backend verändert und anderen über ein Netzwerk bereitstellt, muss ihnen den geänderten
Quellcode zugänglich machen (Abschnitt 13 der Lizenz).
