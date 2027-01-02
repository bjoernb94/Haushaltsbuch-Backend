# Betrieb

Lokale Umgebung mit Docker Compose, Betrieb per Compose aus den Images und Update, Einrichtung von Keycloak,
Konfiguration, prod, personenbezogene Daten und Secrets, Systemstatus; am Ende [Fehlerbilder](#fehlerbilder) als Einstieg nach Symptom.
Zum Starten des Backends siehe [README](../README.md#starten).

## Docker Compose

`compose.yaml` enthält die lokale Entwicklungsumgebung: PostgreSQL (App-Datenbank `haushaltsbuch` plus
separate `keycloak`-Datenbank), Keycloak mit Realm-Import und Mailpit. Sie startet getrennt vom Backend, über die
Run Configurations „Umgebung starten“ und „Umgebung stoppen“ oder von Hand:

```bash
podman compose up -d   # oder docker compose up -d
podman compose stop    # anhalten, die Daten bleiben im Volume postgres-data
```

So lässt sich das Backend neu starten, ohne dass die Datenbank neu startet. Spring Boot kann die Umgebung
auch selbst mitstarten (`DOCKER_COMPOSE_ENABLED=true`), das ist aber aus.

Der Keycloak-Container hängt vom PostgreSQL-Container aus `compose.yaml` ab. Läuft auf Port 5432
bereits eine andere PostgreSQL-Instanz, `POSTGRES_PORT` auf einen freien Port setzen
(z.&nbsp;B. `POSTGRES_PORT=5433`). Das Init-Skript unter `docker/postgres/init/` legt die
Keycloak-Datenbank nur beim allerersten Start des Volumes an; bei einem bestehenden Volume
muss sie bereits existieren. Fehlt sie, startet Keycloak nicht; dann Benutzer und Datenbank von Hand anlegen (Werte
von `KEYCLOAK_DB_USER`, `KEYCLOAK_DB_PASSWORD` und `KEYCLOAK_DB`, hier die Defaults; gibt es den Benutzer schon,
scheitert nur die erste Anweisung) und Keycloak neu starten:

```bash
podman compose exec postgres psql -U haushaltsbuch -d haushaltsbuch \
  -c "CREATE USER keycloak WITH PASSWORD 'keycloak'" -c "CREATE DATABASE keycloak OWNER keycloak"
podman compose restart keycloak
```

Mailpit ist ein SMTP-Server für die Entwicklung: Er nimmt jede Mail des Backends an, egal an wen, und stellt keine zu.
Zu sehen sind die Mails samt Anhängen unter http://localhost:8025, bis der Container neu erstellt wird.

Variablen für `compose.yaml` (per Umgebung oder `.env`-Datei):

| Variable                  | Default         |
|---------------------------|-----------------|
| `POSTGRES_PORT`           | `5432`          |
| `POSTGRES_DB`             | `haushaltsbuch` |
| `POSTGRES_USER`           | `haushaltsbuch` |
| `POSTGRES_PASSWORD`       | `haushaltsbuch` |
| `KEYCLOAK_DB`             | `keycloak`      |
| `KEYCLOAK_DB_USER`        | `keycloak`      |
| `KEYCLOAK_DB_PASSWORD`    | `keycloak`      |
| `KEYCLOAK_PORT`           | `8180`          |
| `KEYCLOAK_ADMIN`          | `admin`         |
| `KEYCLOAK_ADMIN_PASSWORD` | `admin`         |
| `KEYCLOAK_CLIENT_SECRET`  | `dev-secret`    |
| `MAILPIT_SMTP_PORT`       | `1025`          |
| `MAILPIT_PORT`            | `8025` (Oberfläche) |

## Betrieb per Compose

Jedes Release hat ein Paket `haushaltsbuch-<version>.tar.gz` (erzeugt von `scripts/betrieb-paket.sh`) mit
`compose.yaml`, `.env.beispiel`, dem Skript `update.sh` für das [Update](#update), der Konfiguration von Caddy, dem
Skript der [Sicherung](#sicherung), dem Realm-Import und dem Init-Skript der Datenbank. Damit startet die ganze
Anwendung aus den veröffentlichten, öffentlichen Images (ohne Anmeldung bei `ghcr.io`): PostgreSQL, Keycloak, Backend
(Profil `prod`), Frontend, Caddy als Reverse Proxy mit [HTTPS](#https) und die tägliche Sicherung.

1. Paket entpacken und darin `.env` aus `.env.beispiel` anlegen. Pflicht sind alle Werte ohne Standard; fehlt
   einer, bricht Compose mit einer Meldung ab. Passwörter und
   Secret zufällig wählen, z.&nbsp;B. `openssl rand -base64 32`. `HAUSHALTSBUCH_STAGE` ist `PROD` für echte
   Daten oder `DEV` für eine Testinstanz (die Oberfläche zeigt dann einen Streifen). `HAUSHALTSBUCH_ADRESSE` und
   `HAUSHALTSBUCH_TLS` legen fest, wie die Geräte die Anwendung erreichen, siehe [HTTPS](#https). Für die Mails
   braucht es einen SMTP-Zugang, siehe [Mailversand](#mailversand).
2. `instanz.json` mit den Angaben des Betreibers für Impressum und Datenschutz neben `compose.yaml` legen
   (Format unter
   [Angaben des Betreibers](https://github.com/bjoernb94/Haushaltsbuch-Frontend/blob/main/docs/betrieb.md#angaben-des-betreibers)
   im Frontend). Nie die Beispieldatei aus dem Frontend-Repo verwenden; ohne Datei zeigen beide Seiten nur
   einen Hinweis.
3. Starten: `podman compose up -d` (oder `docker compose up -d`). Die Anwendung ist danach unter
   `https://<HAUSHALTSBUCH_ADRESSE>` erreichbar (mit `:<Port>`, wenn `HAUSHALTSBUCH_HTTPS_PORT` nicht 443 ist),
   auch von anderen Geräten im Netz. Rootless Podman braucht mindestens
   Version 6.2.1: Ältere Versionen scheitern mit crun 1.31 an jedem `exec` („write to /proc/self/oom_score_adj:
   Permission denied“), dann wird PostgreSQL nie `healthy` und das Backend startet nicht (#133).

Erreichbar ist nur Caddy; Frontend, Backend, Keycloak und PostgreSQL bleiben im internen Compose-Netz und sprechen
dort ohne TLS miteinander, auch das Backend mit Keycloak (die Passwörter verlassen den Rechner dabei nicht). Läuft
Keycloak auf einem anderen Rechner, gehört die Verbindung auf HTTPS. Das Backend wartet mit dem Start auf
PostgreSQL, das Frontend auf das Backend (Healthcheck auf die Probe `readiness`, siehe [Systemstatus](#systemstatus)).
Die Keycloak-Admin-Oberfläche ist nicht veröffentlicht, ein Konto sperren oder löschen geht über
`podman compose exec keycloak /opt/keycloak/bin/kcadm.sh …` mit dem Bootstrap-Admin `admin` und
`KEYCLOAK_ADMIN_PASSWORD`. `KEYCLOAK_CLIENT_SECRET` wirkt nur beim ersten Start (Realm-Import); die Daten
liegen im Volume `postgres-data`.

### HTTPS

Caddy beendet TLS und leitet HTTP auf HTTPS um ([Reverse Proxy](#reverse-proxy),
[ADR 0055](entscheidungen/0055-https-im-betriebspaket-mit-caddy.md)). Es gibt zwei Arten, an ein
Zertifikat zu kommen, `HAUSHALTSBUCH_TLS` wählt sie:

| `HAUSHALTSBUCH_TLS` | `HAUSHALTSBUCH_ADRESSE` | Voraussetzung | Auf den Geräten |
|---|---|---|---|
| E-Mail-Adresse | öffentliche Domain, z.&nbsp;B. `haushaltsbuch.example.org` | Domain zeigt auf den Rechner, Port 80 von außen erreichbar (Prüfung von Let's Encrypt) | nichts |
| `internal` | Name im Heimnetz oder IP-Adresse, z.&nbsp;B. `haushaltsbuch.fritz.box` oder `192.168.1.20` | keine | einmal das Root-Zertifikat installieren |

Mit **`internal`** stellt Caddy die Zertifikate selbst aus. Browser und Apps vertrauen ihnen erst, wenn das Gerät
das Root-Zertifikat kennt; bis dahin warnen sie. Es liegt im Volume `caddy-data`:

```bash
podman compose cp caddy:/data/caddy/pki/authorities/local/root.crt haushaltsbuch-root.crt
```

Die Datei auf jedem Gerät als vertrauenswürdige Zertifizierungsstelle installieren (Windows: *Zertifikat
installieren* → *Vertrauenswürdige Stammzertifizierungsstellen*; macOS: Schlüsselbund, *Immer vertrauen*; iOS:
Profil installieren, dann unter *Info* → *Zertifikatsvertrauenseinstellungen* einschalten; Android: *Sicherheit* →
*CA-Zertifikat*). Das Root-Zertifikat gilt zehn Jahre. Geht das Volume `caddy-data` verloren, erzeugt Caddy ein
neues, und alle Geräte brauchen es erneut. Android-Apps vertrauen selbst installierten Zertifikaten nur, wenn die App
es erlaubt; für eine App ist eine eigene Domain der bessere Weg.

**Eigene Domain nur im Heimnetz** (Zertifikat von Let's Encrypt, ohne offenen Port): geht mit der DNS-Prüfung von
Let's Encrypt, die Caddy nur mit dem Plugin des DNS-Anbieters kann. Dafür ein eigenes Image von Caddy mit dem Plugin
bauen und im Caddyfile `tls { dns <anbieter> … }` setzen; das Paket liefert das nicht mit.

**Ports:** Standard sind 443 und 80 (`HAUSHALTSBUCH_HTTPS_PORT`, `HAUSHALTSBUCH_HTTP_PORT`). Rootless Podman darf
Ports unter 1024 erst nach `sudo sysctl net.ipv4.ip_unprivileged_port_start=80` öffnen (dauerhaft in
`/etc/sysctl.d/`); sonst andere Ports wählen, z.&nbsp;B. 8443, und im Router 443 darauf weiterleiten. Let's Encrypt
prüft immer über Port 80 von außen.

### Sicherung

Der Dienst `sicherung` sichert beide Datenbanken (App und Keycloak) mit `pg_dumpall`: beim Start und danach alle
24 Stunden, als `sicherungen/haushaltsbuch-<datum>-<zeit>.sql.gz` neben `compose.yaml`. Er hebt `SICHERUNG_TAGE`
Tage auf (Standard 14) und löscht ältere. Eine abgebrochene Sicherung bleibt als `.teil` liegen;
`podman compose logs sicherung` zeigt jede Sicherung mit ihrer Größe.

Das schützt vor Bedienfehlern und kaputten Updates, nicht vor dem Verlust des Rechners: Die Sicherungen gehören
zusätzlich an einen anderen Ort (externe Platte, NAS, verschlüsselt in die Cloud), und das ist Sache des
Betreibers. Sie enthalten Passwort-Hashes und alle Fachdaten, auch Kontoauszüge; wie `.env` schützen
([Secrets](#secrets)).

**Zurückspielen** in eine leere Instanz (dieselbe oder eine neue, mit derselben `.env`):

```bash
podman compose down                       # alles anhalten
podman volume rm haushaltsbuch_postgres-data
podman compose up -d postgres             # leere Datenbank, das Init-Skript legt die von Keycloak an
gzip -dc sicherungen/haushaltsbuch-….sql.gz \
  | podman compose exec -T postgres psql -U haushaltsbuch -d postgres
podman compose up -d
```

Die Fehler „role … already exists“ und „database … already exists“ beim Einspielen sind erwartet (Init-Skript).
Die Wiederherstellung einmal ausprobieren, bevor man sich auf die Sicherung verlässt, z.&nbsp;B. mit einer
Testinstanz auf einem anderen Rechner.

### Update

Gilt für jedes Release. Was ein Release darüber hinaus von Hand braucht (z.&nbsp;B. eine Einstellung in Keycloak),
steht in seinen Release Notes; wer Versionen überspringt, führt die Schritte aller übersprungenen Releases aus.

Die Schritte 2 bis 7 erledigt `update.sh` aus dem Paket (`betrieb/update.sh`), nach den Release Notes und vor dem
Start:

```bash
./update.sh --von ../haushaltsbuch-0.3.0 --nur-pruefen   # nur prüfen, nichts ändern
./update.sh --von ../haushaltsbuch-0.3.0                 # prüfen, sichern, aktualisieren, Version prüfen
```

Es übernimmt `.env` und `instanz.json` aus dem bisherigen Verzeichnis, wenn sie fehlen, und prüft vor jeder Änderung
mehr als Compose: Pflichtwerte (alle mit `${…:?}` in `compose.yaml`), das Format von `MAIL_ABSENDER`, `MAIL_PORT`
und `HAUSHALTSBUCH_STAGE`, den Aufbau der `instanz.json` wie das Frontend und die Version von rootless Podman.
Die Sicherung legt es mit dem bisherigen Paket an, als `sicherung-vor-<version>-<zeit>.sql` im neuen Verzeichnis,
nur für den Betreiber lesbar. Ohne `--von` aktualisiert es im eigenen Verzeichnis, wenn dort schon die neue
`compose.yaml` liegt. Es braucht `python3`; Compose ruft es als `podman compose` auf, ohne Podman
als `docker compose`, anders über `COMPOSE`, z.&nbsp;B. `COMPOSE=docker-compose ./update.sh`. Kommen neue
Sprachen der Oberfläche dazu, braucht `SPRACHEN` im Skript sie auch.

Von Hand:

1. **Release Notes lesen**, auch die der übersprungenen Releases.
2. **Datenbank sichern**, im Verzeichnis des bisherigen Pakets:
   `podman compose exec postgres pg_dumpall -U haushaltsbuch > sicherung.sql`. Das sichert die App-Datenbank und
   die von Keycloak. Beide migrieren ihr Schema beim Start (das Backend mit Flyway, Keycloak selbst); zurück auf die
   alte Version geht danach nur über diese Sicherung.
3. **Neues Paket entpacken** und `.env` und `instanz.json` aus dem bisherigen Verzeichnis hineinkopieren. Ein
   eigenes Verzeichnis je Version ist kein Problem: `compose.yaml` legt den Projektnamen `haushaltsbuch` fest,
   Compose nutzt also dasselbe Volume `postgres-data`.
4. **`.env` mit der neuen `.env.beispiel` vergleichen** und neue Variablen ergänzen. Fehlt eine Pflichtangabe,
   bricht Compose mit einer Meldung ab; neue optionale fallen sonst nicht auf.
   Ebenso den Aufbau der `instanz.json` mit den
   [Angaben des Betreibers](https://github.com/bjoernb94/Haushaltsbuch-Frontend/blob/main/docs/betrieb.md#angaben-des-betreibers)
   vergleichen, hier meldet Compose nichts: Passt er nicht, zeigen Impressum und Datenschutz nur einen Hinweis statt
   der Angaben. Zuletzt geändert mit v0.3.1: `rechtsgrundlage` und `speicherort` stehen je Sprache unter `texte`.
5. **Images holen und starten:** `podman compose pull`, dann `podman compose up -d` (oder `docker compose …`).
   Compose startet nur die Container mit neuem Image neu; mit `pull` vorher ist die Anwendung kürzer weg. Backend
   und Frontend gehören zusammen, das Paket startet beide in derselben Version.
6. **Keycloak neu starten, wenn PostgreSQL neu gestartet ist** (neues Image), Keycloak aber nicht:
   `podman compose restart keycloak`. Keycloak hält sonst die beendeten Verbindungen im Pool, und die ersten
   Anmeldungen und Registrierungen scheitern mit 500, bis alle einmal verworfen sind. Das Backend prüft seine
   Verbindungen vor der Benutzung und braucht das nicht. Dasselbe gilt für die lokale Umgebung aus `compose.yaml`.
7. **Prüfen:** `https://<HAUSHALTSBUCH_ADRESSE>/actuator/info` zeigt die neue Version, die Anmeldeseite den
   [Systemstatus](#systemstatus). Startet das Backend nicht, steht der Grund in `podman compose logs backend`, meist
   eine Migration, die bewusst abbricht, statt Daten still zu korrigieren.

Nur bei neuen Instanzen wirken der Realm-Import (`keycloak/import/`, auch `KEYCLOAK_CLIENT_SECRET`) und das
Init-Skript der Datenbank (`postgres/init/`). Ändert ein Release sie, braucht eine bestehende Instanz einen Schritt
von Hand, und der steht in den Release Notes.

## Keycloak einrichten

Der Realm `haushaltsbuch` liegt versioniert unter `docker/keycloak/import/haushaltsbuch-realm.json`
und wird beim Start mit `--import-realm` eingespielt (in `compose.yaml` bereits gesetzt). Der Import
greift nur, wenn es den Realm noch nicht gibt; ein bestehender Realm wird nicht verändert.
Änderungen an der Datei wirken daher nur auf neue Keycloak-Instanzen, in bestehenden muss man sie
von Hand nachziehen.

- **Client-Secret:** steht nicht in der Datei, sondern wird beim Import aus der Umgebungsvariablen
  `KEYCLOAK_CLIENT_SECRET` des Keycloak-Containers gelesen (Default `dev-secret`, passend zum
  Default des Backends in dev).
- **Nutzer:** enthält der Import keine, nur den Service Account des Clients.
- **Client-Scopes:** Der Import setzt am Client `haushaltsbuch-backend` beide Listen, `defaultClientScopes` (die
  Standardliste von Keycloak) und `optionalClientScopes` (die Standardliste plus `kc-admin-api`). Eine angegebene
  Liste ersetzt die Standardliste; fehlte `defaultClientScopes`, bekäme der Client gar keine Default-Scopes, und den
  Anmelde-Tokens fehlten Name und E-Mail.
- **Einzeln gestarteter Container** (ohne `compose.yaml`): Verzeichnis einbinden und Import
  aktivieren, z.&nbsp;B.

  ```bash
  podman run -d --name keycloak -p 8180:8080 \
    -v ./docker/keycloak/import:/opt/keycloak/data/import:ro,Z \
    -e KEYCLOAK_CLIENT_SECRET=dev-secret \
    -e KC_BOOTSTRAP_ADMIN_USERNAME=admin -e KC_BOOTSTRAP_ADMIN_PASSWORD=admin \
    quay.io/keycloak/keycloak:26.8.4 start-dev --import-realm
  ```

  (`:Z` setzt das SELinux-Label, z.&nbsp;B. unter Fedora; ohne Angabe von `KC_DB*` speichert
  Keycloak in einer internen Datenbank im Container.)

Die folgenden Schritte beschreiben, was der Import einrichtet. Sie dienen als Referenz, z.&nbsp;B.
um eine bestehende Instanz von Hand anzupassen (Admin-Konsole lokal http://localhost:8180,
Dev-Zugang `admin` / `admin`, alle Schritte außer dem ersten im Realm `haushaltsbuch`):

1. **Realm anlegen:** Realm-Auswahl oben links → *Create realm* → Name `haushaltsbuch`.
2. **Login-Einstellungen:** *Realm settings* → Reiter *Login*:
   - *User registration* **aus**: Konten entstehen nur über `POST /api/registrierung`, damit
     zu jedem Konto auch ein Nutzer mit Komponenten in unserer Datenbank existiert.
   - *Login with email* **an**
   - *Duplicate emails* **aus**: Die Registrierung erkennt vergebene E-Mail-Adressen an der
     Antwort 409 von Keycloak.
3. **Passwort-Richtlinie:** *Authentication* → Reiter *Policies* → *Password policy*.
   Die Richtlinie ist maßgeblich: Das Backend prüft Passwörter nicht selbst, sondern liefert die Regeln an die SPA
   aus ([Passwortrichtlinie](api.md#passwortrichtlinie)); eine Änderung wirkt nach spätestens fünf Minuten, ohne
   Release. Verstöße meldet das Backend als Feldfehler mit der verletzten Regel.
4. **Client anlegen:** *Clients* → *Create client*:
   - *Client type* `OpenID Connect`, *Client ID* `haushaltsbuch-backend`
   - *Client authentication* **an** (Confidential Client)
   - *Authentication flow*: *Direct access grants* **an** (Anmeldung mit E-Mail und Passwort
     über das Backend), *Service accounts roles* **an** (Registrierung), *Standard flow* **aus**
     (es gibt keine Weiterleitung zu Keycloak, Redirect-URIs werden daher nicht gebraucht)
5. **Rolle für den Service Account:** *Clients* → `haushaltsbuch-backend` → Reiter
   *Service account roles* → *Assign role* → Filter *Filter by clients* → `manage-users` und `view-realm` von
   `realm-management` zuweisen. Ohne `manage-users` schlägt die Registrierung mit einem Fehler der
   Admin API fehl; die Rolle deckt auch das Löschen ab (siehe [Konten und Registrierung](#konten-und-registrierung)).
   Ohne `view-realm` kann das Backend die Passwortrichtlinie und die [Sitzungsdauer](#sitzungsdauer) nicht lesen
   (siehe [Rolle `view-realm` nachtragen](#rolle-view-realm-nachtragen)).
   Dieselben beiden Rollen gehören in den Scope des Clients: Reiter *Client scopes* →
   `haushaltsbuch-backend-dedicated` → Reiter *Scope* → *Full scope allowed* **aus**, dann *Assign role* →
   *Filter by clients* → `manage-users` und `view-realm` von `realm-management`. Mit *Full scope allowed* stünden
   alle Rollen des Nutzers im Token; Keycloak hält den Schalter für veraltet und warnt bei jedem Token (siehe
   [Full scope nachtragen](#full-scope-nachtragen)). Fehlt eine Rolle nur im Scope, fehlt sie im Token des Service
   Accounts genauso, als wäre sie nicht zugewiesen.
6. **Client-Scope für die Admin API:** *Clients* → `haushaltsbuch-backend` → Reiter *Client scopes* →
   *Add client scope* → `kc-admin-api` als **Optional** hinzufügen. Ab Keycloak 26.8.2 lehnt die Admin API Tokens
   ohne diesen Scope mit 401 ab. Das Backend fordert ihn nur für den Service Account an (`scope: kc-admin-api` an der
   Registrierung `keycloak-admin`); als *Default* stünde die Admin-API-Audience auch in jedem Anmelde-Token der
   Nutzer. Den Scope selbst legt Keycloak an, beim Import wie beim Upgrade eines bestehenden Realms.
7. **Client-Secret:** Reiter *Credentials* → *Client Secret* kopieren und als
   `KEYCLOAK_CLIENT_SECRET` setzen (der Import setzt es aus derselben Variablen).
8. **Sperre nach Fehlversuchen:** *Realm settings* → Reiter *Security defenses* →
   *Brute force detection* einschalten, *Max login failures* 10 (der Keycloak-Standard 30 ist zu großzügig). Das
   Login-Formular der SPA prüft Passwörter über das Backend; ohne Sperre ließen sie sich dort beliebig durchprobieren.
   Die Sperre ist vorübergehend und wächst mit jedem weiteren Fehlversuch.
9. **Keine Pflichtschritte:** Unter *Authentication* → *Required actions* keine Aktion als
   *Default action* aktivieren und Konten nicht mit temporärem Passwort anlegen. Die Seiten, auf
   denen Keycloak solche Schritte abfragt, werden nie angezeigt; ein Konto mit offenem
   Pflichtschritt kann sich nicht anmelden (Antwort 403, `code` `ANMELDUNG_NICHT_EINGERICHTET`).

Benutzer werden mit der E-Mail-Adresse als Benutzername angelegt.

*Require SSL* (*Realm settings* → *General*) setzt der Import aus `KEYCLOAK_SSL_REQUIRED` des Keycloak-Containers:
im Betriebspaket `external` (ohne HTTPS nur aus dem internen Netz, also nur das Backend und `kcadm.sh` im
Container), lokal `none`. Hinter dem Port-Forwarding von Podman gelten Anfragen nicht als lokal; mit `external`
lehnte Keycloak die Admin-Konsole unter http://localhost:8180 daher ab.

### Realm absichern nachtragen

Für eine Instanz, die vor v0.4.0 eingerichtet wurde: Der Import setzt *Require SSL* `external` und 10 Fehlversuche
bis zur Sperre nur in neuen Realms. Im Verzeichnis des Betriebspakets:

```bash
set -a; . ./.env; set +a
K="podman compose exec keycloak /opt/keycloak/bin/kcadm.sh"
$K config credentials --server http://localhost:8080 --realm master --user admin --password "$KEYCLOAK_ADMIN_PASSWORD"
$K update realms/haushaltsbuch -s sslRequired=external -s failureFactor=10
$K get realms/haushaltsbuch --fields sslRequired,failureFactor
```

Die Ausgabe zeigt `external` und `10`. Ein Neustart ist nicht nötig.

### Sitzungsdauer

Wie lange eine Anmeldung hält, legen der Realm und das Backend gemeinsam fest (Verhalten für die SPA:
[Sitzung](api.md#sitzung)):

| Einstellung                                         | Import / Standard | Wirkung                                           |
|-----------------------------------------------------|-------------------|---------------------------------------------------|
| *Realm settings* → *Tokens* → *Access Token Lifespan* | 5 Minuten       | so oft prüft das Backend die Sitzung bei Keycloak  |
| *Realm settings* → *Sessions* → *SSO Session Idle*    | 30 Minuten      | Ablauf ohne Aktivität                              |
| *Realm settings* → *Sessions* → *SSO Session Max*     | 10 Stunden      | festes Ende, auch mit Aktivität                    |
| `server.servlet.session.timeout` (Backend)          | 30 Minuten        | Ablauf der Session im Backend ohne Request       |

*SSO Session Idle* und der Session-Timeout sollten gleich lang sein; es gilt das Kürzere. Die Sessions liegen in der
Datenbank (Tabellen `spring_session*`, [ADR 0002](entscheidungen/0002-anmeldung-ueber-backend.md#ergänzung-sessions-in-der-datenbank)):
Ein Neustart oder Update des Backends meldet niemanden ab, abgelaufene Sessions löscht das Backend selbst. Nur wenn
ein Update die gespeicherten Sessions nicht mehr lesen kann, ist jeder einmal abgemeldet (Warnung
*„Session-Attribut nicht lesbar“* im Log). *Revoke Refresh Token* im Realm muss aus bleiben (Standard), weil parallele
Requests derselben Session das Token beide erneuern können. *SSO Session Max* liest das
Backend bei der Anmeldung über die Admin API (Rolle `view-realm`, höchstens alle zehn Minuten neu) und rechnet damit
den Header `Sitzung-Max-Rest`; eine Änderung gilt für neue Anmeldungen. Kann es den Wert nicht lesen, scheitert die
Anmeldung (503 bei Timeout, sonst 500 mit *„Keycloak returned no ssoSessionMaxLifespan for the realm“* im Log).

### Scope `kc-admin-api` nachtragen

Für eine bestehende Instanz nach dem Update von v0.1.0 auf Keycloak 26.8.2 (Schritt 6 oben, ohne Admin-Konsole):
Ohne den Scope scheitert jede Registrierung (500, im Log des Backends `invalid_scope`), Anmeldungen gehen weiter. Im Verzeichnis
des Betriebspakets; `KEYCLOAK_ADMIN_PASSWORD` steht nur in der `.env`, deshalb zuerst einlesen. In der lokalen
Umgebung im Repo ohne `.env`, das Passwort ist dort `admin`.

```bash
set -a; . ./.env; set +a
K="podman compose exec keycloak /opt/keycloak/bin/kcadm.sh"
$K config credentials --server http://localhost:8080 --realm master --user admin --password "$KEYCLOAK_ADMIN_PASSWORD"
CID=$($K get clients -r haushaltsbuch -q clientId=haushaltsbuch-backend --fields id --format csv --noquotes)
SID=$($K get client-scopes -r haushaltsbuch --fields id,name --format csv --noquotes | grep ',kc-admin-api$' | cut -d, -f1)
$K update clients/$CID/optional-client-scopes/$SID -r haushaltsbuch
$K get clients/$CID/optional-client-scopes -r haushaltsbuch --fields name --format csv --noquotes
```

Die letzte Zeile muss `kc-admin-api` enthalten. Danach klappt die Registrierung wieder; ein Neustart ist nicht
nötig.

### Rolle `view-realm` nachtragen

Für eine bestehende Instanz nach dem Update auf v0.3.0 (Schritt 5 oben, ohne Admin-Konsole); der Import ergänzt die
Rolle nur in neuen Realms. Ohne sie liefert Keycloak 26 den Realm gekürzt ohne Passwortrichtlinie (nicht 403).
`GET /api/nutzer/passwortrichtlinie` und `POST /api/registrierung` antworten dann mit 500, die SPA sperrt die
Registrierung, und im Log steht *„Keycloak returned no password policy with rules for the realm“*. Dieselbe Meldung
kommt, wenn der Realm keine Passwortrichtlinie hat (*Authentication* → *Policies* → *Password policy*); das
Backend kann beides nicht unterscheiden. Außerdem fehlt dem Backend ohne die Rolle *SSO Session Max*, jede Anmeldung
scheitert dann mit 500 (siehe [Sitzungsdauer](#sitzungsdauer)). Wie oben im Verzeichnis des Betriebspakets bzw. lokal im Repo mit dem Passwort
`admin`:

```bash
set -a; . ./.env; set +a
K="podman compose exec keycloak /opt/keycloak/bin/kcadm.sh"
$K config credentials --server http://localhost:8080 --realm master --user admin --password "$KEYCLOAK_ADMIN_PASSWORD"
$K add-roles -r haushaltsbuch --uusername service-account-haushaltsbuch-backend --cclientid realm-management --rolename view-realm
$K get-roles -r haushaltsbuch --uusername service-account-haushaltsbuch-backend --cclientid realm-management --effective --fields name --format csv --noquotes
```

Die Ausgabe muss `view-realm` enthalten. Ein Neustart ist nicht nötig, das nächste Token des Service Accounts hat die
Rolle (spätestens nach dessen Ablauf, Standard 5 Minuten).

### Full scope nachtragen

Für eine bestehende Instanz nach dem Update auf v0.4.0 (Schritt 5 oben, ohne Admin-Konsole); der Import schaltet *Full
scope allowed* nur in neuen Realms aus. Solange der Schalter an ist, steht im Log von Keycloak bei jedem Token
*„Client 'haushaltsbuch-backend' in the realm 'haushaltsbuch' has 'Full scope allowed' switch enabled“*; das Backend
funktioniert trotzdem. Die Befehle tragen zuerst die beiden Rollen in den Scope ein und schalten erst dann den
Schalter aus, damit dem Service Account keine Rolle fehlt. Wie oben im Verzeichnis des Betriebspakets bzw. lokal im
Repo mit dem Passwort `admin`:

```bash
set -a; . ./.env; set +a
K="podman compose exec keycloak /opt/keycloak/bin/kcadm.sh"
$K config credentials --server http://localhost:8080 --realm master --user admin --password "$KEYCLOAK_ADMIN_PASSWORD"
CID=$($K get clients -r haushaltsbuch -q clientId=haushaltsbuch-backend --fields id --format csv --noquotes)
RID=$($K get clients -r haushaltsbuch -q clientId=realm-management --fields id --format csv --noquotes)
ROLLEN="[$($K get clients/$RID/roles/manage-users -r haushaltsbuch --fields id,name),$($K get clients/$RID/roles/view-realm -r haushaltsbuch --fields id,name)]"
$K create clients/$CID/scope-mappings/clients/$RID -r haushaltsbuch -b "$ROLLEN"
$K update clients/$CID -r haushaltsbuch -s fullScopeAllowed=false
$K get clients/$CID/scope-mappings/clients/$RID -r haushaltsbuch --fields name --format csv --noquotes
```

Die Ausgabe muss `manage-users` und `view-realm` enthalten. Ein Neustart ist nicht nötig, das nächste Token des
Service Accounts hat nur noch diese Rollen (spätestens nach Ablauf des alten, Standard 5 Minuten). Scheitert danach
die Registrierung oder fehlt die Passwortrichtlinie, fehlt eine der beiden Rollen im Scope.

### Konten und Registrierung

Ablauf: Erst wird das Konto über die Keycloak Admin API angelegt, dann der Nutzer gespeichert. Schlägt das Speichern
fehl, wird das Konto wieder gelöscht. Schlägt
auch das Löschen fehl, steht im Log *„Konto … konnte nicht gelöscht werden und muss manuell
entfernt werden“*; das Konto dann in Keycloak unter *Users* löschen.

Antwortet Keycloak beim Anlegen nicht rechtzeitig (503 `KEYCLOAK_NICHT_ERREICHBAR`), kann das Konto
trotzdem entstanden sein, ohne dass das Backend davon weiß. Eine neue Registrierung scheitert dann mit
`EMAIL_BEREITS_VERGEBEN`.

Ein Konto, das nur in Keycloak existiert (nach den Fällen oben oder direkt in Keycloak angelegt), hat
keinen Nutzer in unserer Datenbank. Die Anmeldung weist es nach der Passwortprüfung
mit 403 `KONTO_UNVOLLSTAENDIG` ab und beendet die Sitzung bei Keycloak wieder; im Log steht
*„Konto `<Keycloak-ID>` ist im Backend nicht registriert, Anmeldung abgewiesen.“* Meldet sich der Nutzer beim
Support: Das Konto in Keycloak unter *Users* suchen (über die E-Mail-Adresse des Nutzers oder die ID aus
dem Log) und löschen. Danach kann er sich neu registrieren. Konten deshalb nicht direkt in Keycloak
anlegen, sondern über die Registrierung.

Den Haushalt richtet der Nutzer danach selbst ein (Schritt 2, [API](api.md#haushalt-einrichten)). Ein Nutzer ohne
Haushalt ist kein Fehler: Er wird angemeldet und landet wieder bei Schritt 2. Solche Konten werden bisher nicht
aufgeräumt.

### Konto löschen

Nutzer löschen ihr Konto selbst ([API](api.md#konto-löschen)). Ablauf: Passwort bei Keycloak prüfen (antwortet
Keycloak nicht, wird nichts gelöscht), dann in einer Transaktion den Nutzer aus seinem Haushalt entfernen, den
Haushalt mit allen Fachdaten löschen, wenn er das letzte Mitglied war, und den Nutzer mit einem offenen Datenexport
löschen. Erst danach wird das
Konto über die Keycloak Admin API gelöscht, weil sich das nicht zurückrollen lässt: Im schlimmsten Fall bleibt nur das
Konto in Keycloak übrig (Name, E-Mail, Passwort-Hash), nie Finanzdaten ohne Konto.

Scheitert nur das Löschen in Keycloak, steht im Log *„Konto `<Keycloak-ID>` konnte nach dem Löschen der Daten nicht in
Keycloak gelöscht werden und muss manuell entfernt werden.“* und die SPA bittet den Nutzer, sich an den Support zu
wenden. Das Konto dann in Keycloak unter *Users* suchen (über die E-Mail-Adresse des Nutzers oder die ID aus dem Log)
und löschen, wie unter [Konten und Registrierung](#konten-und-registrierung). Bis dahin weist die Anmeldung es mit
`KONTO_UNVOLLSTAENDIG` ab.

### Für prod zusätzlich

Das [Betriebspaket](#betrieb-per-compose) erledigt das meiste: Keycloak läuft mit `start` (nicht `start-dev`), nur
im internen Netz, *Require SSL* `external`, das Secret kommt aus `.env`, alle Variablen des Backends sind gesetzt.
Von Hand bleibt:

- **Bootstrap-Admin ersetzen:** Der Bootstrap-Admin `admin` ist nur für den Anfang gedacht, Keycloak warnt bei jedem
  Start. Ein eigenes Admin-Konto im Realm `master` anlegen, ihm die Rolle `admin` geben und `admin` löschen:

  ```bash
  $K create users -r master -s username=<name> -s enabled=true
  $K set-password -r master --username <name> --new-password '<passwort>'
  $K add-roles -r master --uusername <name> --rolename admin
  $K config credentials --server http://localhost:8080 --realm master --user <name> --password '<passwort>'
  $K delete users/$($K get users -r master -q username=admin --fields id --format csv --noquotes) -r master
  ```

  (`K` und die erste Anmeldung wie unter [Realm absichern nachtragen](#realm-absichern-nachtragen).) Danach gilt
  `KEYCLOAK_ADMIN_PASSWORD` nicht mehr; die Befehle in dieser Doku dann mit dem eigenen Konto ausführen.
- **Keycloak auf einem anderen Rechner:** Dann mit HTTPS und eigenem Hostnamen betreiben und `KEYCLOAK_ISSUER_URI`
  und `KEYCLOAK_ADMIN_URI` auf `https://…` setzen; das Backend schickt Passwörter an Keycloak. Im Profil `prod`
  gibt es für `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET` und `KEYCLOAK_ADMIN_URI` keine
  Defaults.

## Konfiguration

Die Konfiguration liegt ausschließlich in `src/main/resources/application.yml`
(Profile `dev` und `prod`). Werte kommen aus Umgebungsvariablen; im Profil `dev`
gibt es Defaults für die lokale Entwicklung, im Profil `prod` sind alle Variablen Pflicht.

| Variable                 | Dev-Default                                      |
|--------------------------|--------------------------------------------------|
| `DB_URL`                 | `jdbc:postgresql://localhost:5432/haushaltsbuch` |
| `DB_USERNAME`            | `haushaltsbuch`                                  |
| `DB_PASSWORD`            | `haushaltsbuch`                                  |
| `KEYCLOAK_ISSUER_URI`    | `http://localhost:8180/realms/haushaltsbuch`     |
| `KEYCLOAK_CLIENT_ID`     | `haushaltsbuch-backend`                          |
| `KEYCLOAK_CLIENT_SECRET` | `dev-secret` (passend zum Realm-Import)          |
| `KEYCLOAK_ADMIN_URI`     | `http://localhost:8180/admin/realms/haushaltsbuch` |
| `HAUSHALTSBUCH_STAGE`    | `DEV`                                            |
| `MAIL_HOST`, `MAIL_PORT` | `localhost`, `1025` (Mailpit)                    |
| `MAIL_ABSENDER`          | `Haushaltsbuch <haushaltsbuch@example.org>`      |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_STARTTLS_PFLICHT` | – (nur `prod`)  |
| `DOCKER_COMPOSE_ENABLED` | `false`                                          |

`KEYCLOAK_ADMIN_URI`
zeigt auf die Admin REST API des Realms, über die die Registrierung Konten anlegt; Anmeldung und
Admin API nutzen denselben Client und dasselbe Secret.

`HAUSHALTSBUCH_STAGE` (`DEV` oder `PROD`) nennt die Umgebung der Instanz, die SPA zeigt sie an
(siehe [API](api.md#version-und-umgebung)). Sie hängt nicht am Spring-Profil. Fehlt sie im Profil
`prod` oder hat einen anderen Wert, startet das Backend nicht.

Die Keycloak-Endpunkte sind explizit konfiguriert statt über OIDC-Discovery. Dadurch startet
das Backend auch, wenn Keycloak (noch) nicht erreichbar ist.

Aufrufe an Keycloak (Token-Endpunkt, Schlüssel des Realms, Admin API samt Token des Service Accounts)
brechen nach `spring.http.clients.connect-timeout` (2&nbsp;s) bzw. `spring.http.clients.read-timeout`
(5&nbsp;s) ab. Anmeldung und Registrierung antworten dann mit 503 `KEYCLOAK_NICHT_ERREICHBAR`, im Log
steht *„Keycloak nicht erreichbar bei …“* mit der Ursache. Ändern lassen sich die Werte über
`SPRING_HTTP_CLIENTS_CONNECT_TIMEOUT` und `SPRING_HTTP_CLIENTS_READ_TIMEOUT` (z.&nbsp;B. `10s`). Der
Health-Check hat eigene 2&nbsp;s (siehe [Systemstatus](#systemstatus)).

Produktiv starten mit `SPRING_PROFILES_ACTIVE=prod`. Dort sind der Docker Compose Support
sowie Swagger UI und die OpenAPI-Dokumentation deaktiviert.

### Reverse Proxy

SPA und `/api` laufen unter derselben Origin, CORS ist nicht konfiguriert. In prod endet TLS an einem Reverse Proxy
vor dem nginx des Frontends. Das Backend liest Protokoll, Host, Port und Client-IP aus dessen `X-Forwarded-*`
(`server.forward-headers-strategy: native`). Tomcat glaubt den Headern nur von Adressen im internen Netz (privat
oder lokal, `server.tomcat.remoteip.internal-proxies`); deshalb darf das Backend selbst nie von außen erreichbar
sein. Das nginx reicht die Werte des äußeren Proxys weiter und setzt nur fehlende selbst
([Frontend #396](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/396)).

Den Port braucht Tomcat als eigenen Header `X-Forwarded-Port`: Einen Port in `X-Forwarded-Host` ignoriert es und
nimmt bei `https` ohne den Header 443. Caddy setzt die übrigen `X-Forwarded-*` von sich aus, den Port aber nur, weil
das Caddyfile es verlangt (`HAUSHALTSBUCH_HTTPS_PORT`). Ein anderer Reverse Proxy muss ihn ebenso mitschicken, sonst
zeigen absolute URLs wie der `Location`-Header beim Anlegen bei einem anderen Port als 443 auf den falschen.

Im Profil `prod` tragen `SESSION` und `XSRF-TOKEN` immer `Secure` (`server.servlet.session.cookie.secure`): Die
Anwendung funktioniert dort nur über HTTPS, über HTTP schickt der Browser die Cookies nicht zurück und jede Anmeldung
endet mit 403 `CSRF_TOKEN_UNGUELTIG`. Im Profil `dev` hängt `Secure` daran, ob die Anfrage über HTTPS kam.

### Logs

Das Backend loggt auf die Konsole, als Text. Jede Zeile einer Anfrage nennt in eckigen Klammern Trace-ID, Span-ID und
die Keycloak-ID des angemeldeten Nutzers ([ADR 0054](entscheidungen/0054-trace-id-nach-w3c-trace-context.md)). Die
Trace-ID steht auch in jeder Fehlerantwort (`traceId`), und die SPA zeigt sie bei einem unerwarteten Fehler: Nennt
ein Nutzer sie, findet `podman compose logs backend | grep <traceId>` alle Zeilen dieser Anfrage. Schickt der
Reverse Proxy einen `traceparent`-Header, gilt dessen Trace-ID, dann passt sie auch zu seinem Log.

JSON statt Text (z.&nbsp;B. für Loki oder Elasticsearch) mit `LOGGING_STRUCTURED_FORMAT_CONSOLE` auf `ecs`, `gelf`
oder `logstash`; die IDs stehen dann als eigene Felder darin. Was in Logs stehen darf: [Logs](entwicklung.md#logs).

### Wechselkurse

Für die Umrechnung in die Haushaltswährung lädt das Backend die Euro-Referenzkurse der EZB, nur bei Bedarf und nur
in den Speicher ([ADR 0031](entscheidungen/0031-wechselkurse-nur-im-cache.md)). Es braucht dafür **ausgehenden
HTTPS-Zugriff auf `data-api.ecb.europa.eu`** (Port 443), ohne Schlüssel. Ohne Zugriff startet und läuft es trotzdem,
es fehlen nur die Kurse; im Log steht dann *„Wechselkurse der EZB für … nicht abrufbar“*. Timeouts wie bei Keycloak
(`spring.http.clients.*`). Einstellungen unter `haushaltsbuch.wechselkurse` in `application.yml`, als
Umgebungsvariable z.&nbsp;B. `HAUSHALTSBUCH_WECHSELKURSE_URL`:

| Einstellung          | Standard                                           | Bedeutung                                         |
|----------------------|----------------------------------------------------|---------------------------------------------------|
| `url`                | `https://data-api.ecb.europa.eu/service/data/EXR`  | Dataflow `EXR` des EZB Data Portal                 |
| `veroeffentlichung`  | `16:00`                                            | Ab dann (Werktage, Europe/Berlin) gibt es neue Kurse |
| `erneut-versuchen`   | `30m`                                              | Abstand, solange der Kurs des Tages noch fehlt    |
| `pause-nach-fehler`  | `5m`                                               | Nach einem Fehler so lange nur den Cache nutzen   |

### Mailversand

Das Backend verschickt Mails über einen SMTP-Server ([ADR 0040](entscheidungen/0040-mailversand.md)). Im Profil `prod`
sind alle Angaben Pflicht, fehlt eine, startet es nicht; ob der Zugang stimmt, prüft der Start nicht.

| Variable                | Bedeutung                                                                        |
|-------------------------|----------------------------------------------------------------------------------|
| `MAIL_HOST`, `MAIL_PORT` | SMTP-Server des Anbieters mit STARTTLS, meist Port 587. Port 465 geht nicht      |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Zugang; manche Anbieter verlangen ein eigenes App-Passwort               |
| `MAIL_ABSENDER`         | Adresse, die der Server für diesen Zugang erlaubt, auch als `'Name <adresse>'` (in `.env` in einfachen Anführungszeichen); ohne die spitzen Klammern startet das Backend nicht |
| `MAIL_STARTTLS_PFLICHT` | `true` (Standard im Betriebspaket): ohne STARTTLS keine Mail. `false` nur für eine Testinstanz mit Mailpit, sonst gehen Passwort und Mails womöglich unverschlüsselt durchs Netz |

Das Backend braucht ausgehenden Zugriff auf den Server. Scheitert eine Mail, nennt die Meldung *„Mail could not be
sent: …“* nur die Art des Fehlers und den SMTP-Code, keine Adresse und nicht den Text des Servers:
`MailConnectException` heißt nicht erreichbar, `AuthenticationFailedException` falscher Zugang, `SMTPSendFailedException`
oder `SMTPAddressFailedException` abgelehnt. Die Timeouts stehen unter `spring.mail.properties` in `application.yml`
(5&nbsp;s für die Verbindung, 10&nbsp;s je Antwort und Schreibvorgang). Im [Systemstatus](#systemstatus) kommt der
Mailserver nicht vor.

Eine **Testinstanz** aus dem Betriebspaket kann statt eines echten Servers Mailpit nutzen: als Dienst in ihrer
`compose.yaml` ergänzen (Image wie in der `compose.yaml` des Repos, Oberfläche auf Port 8025), `MAIL_HOST=mailpit`,
`MAIL_PORT=1025`, `MAIL_STARTTLS_PFLICHT=false`, Benutzer und Passwort beliebig.

Lokal von Hand prüfen, mit laufendem Mailpit; die Mail steht danach unter http://localhost:8025:

```bash
MAIL_HANDTEST_AN=test@example.org ./mvnw test -Dtest=MailversandTests#handtest
```

### Datenexport

Nutzer fordern eine Kopie ihrer Daten an ([API](api.md#daten-exportieren)); ein Job im Backend sucht alle 10 Sekunden
offene Aufträge und verschickt sie per [Mail](#mailversand)
([ADR 0041](entscheidungen/0041-datenexport-im-hintergrund.md)). Die Aufträge stehen in `nutzer_datenexport` und
überstehen einen Neustart.

- Scheitert ein Versuch, steht im Log *„Datenexport für Konto `<Keycloak-ID>` gescheitert.“* mit der Ursache: Keycloak
  oder der Mailserver antwortet nicht, oder der Mailserver lehnt die Mail ab, z.&nbsp;B. weil der Anhang zu groß ist. Nach
  drei Versuchen zeigt die SPA den Fehlschlag, und der Nutzer fordert neu an; zu tun ist nur etwas, wenn die Ursache
  bleibt.
- Nach dem Versand ist der nächste Export erst nach 24 Stunden möglich. Kam die Mail nicht an (auch nicht im Spam), gibt
  der Betreiber ihn mit `DELETE FROM nutzer_datenexport WHERE nutzer_id = '<Keycloak-ID>'` früher frei.
- Stürzt das Backend direkt nach dem Versand ab, kommt die Mail doppelt an.
- **Bekanntes Risiko:** Die E-Mail-Adresse ist bis
  [#52](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/52) nicht bestätigt. Hat sich jemand bei der
  Registrierung vertippt, gehen seine Daten an ein fremdes Postfach.
- Meldet sich ein Nutzer, weil er einen Export bekommen, aber nicht angefordert hat (die Mail verweist dafür an den
  Betreiber), nutzt vielleicht jemand sein Konto: in Keycloak unter *Users* ein neues Passwort setzen und die Sitzungen
  beenden.

### Kontoimport

Nutzer laden Kontoauszüge hoch ([API](api/finanzen.md#kontoimport)); ein Job liest sie alle 2 Sekunden im Hintergrund
([ADR 0048](entscheidungen/0048-fortschritt-des-kontoimports-abfragen.md)), ein zweiter löscht stündlich Importe, die
7 Tage niemand geändert und nicht übernommen hat. Die Dateien liegen in der App-Datenbank (`kontoimport_dateiinhalt`),
nicht im Dateisystem.

- **Größe:** höchstens 10&nbsp;MB je Datei, 100&nbsp;MB je Import und 500&nbsp;MB in allen offenen Importen eines
  Haushalts (`finanzen.kontoimport.bearbeitung.Dateigrenzen`, fest im Code); das Backend nimmt Anfragen bis
  11&nbsp;MB an (`spring.servlet.multipart`). Ein Reverse Proxy davor muss das auch: nginx nimmt ohne
  `client_max_body_size` nur 1&nbsp;MB an und antwortet sonst selbst mit 413.
- Jede ausgelassene Datei steht im Log als *„Datei `<ID>` des Kontoimports `<ID>` ausgelassen (`<Grund>`, Format
  …): …“*, dahinter woran es lag, ohne Inhalte der Datei (meist die Meldung der Bibliothek, bei PDFs mit der Seite).
  `NICHT_LESBAR` ist eine Warnung: Das Format ist erkannt, aber der Leser kommt mit der Datei nicht zurecht. Ist es
  ein echter Kontoauszug, fehlt meist etwas im Leser; dann ein Issue in der Bibliothek mit der Meldung anlegen. Die
  SPA zeigt nur den Grund.
- Scheitert ein Versuch nicht an einer Datei, steht im Log *„Lesen im Kontoimport `<ID>` gescheitert.“* mit der
  Ursache; nach drei Versuchen zeigt die SPA den Fehlschlag, und der Nutzer versucht es erneut.
- Eine Datei, an der das Backend abstürzt (z.&nbsp;B. zu wenig Speicher bei einem großen PDF), liest es nach dem
  zweiten Versuch nicht mehr; sie gilt als zu umfangreich (`ZU_UMFANGREICH`), und der Import läuft weiter. Übersteigt
  sie eine Grenze der Bibliothek (etwa Seiten oder Speicher zum Entpacken, siehe ihr README unter „Lesen“), gilt sie
  sofort so.
- **Zeitlimit:** Das Lesen einer Datei dauert höchstens `haushaltsbuch.kontoimport.lese-zeitlimit` (30&nbsp;s,
  änderbar über `HAUSHALTSBUCH_KONTOIMPORT_LESEZEITLIMIT`, z.&nbsp;B. `60s`); danach gilt sie ebenfalls als zu
  umfangreich, im Log steht *„Lesen der Datei `<ID>` nach … abgebrochen“*. Gelesen wird in einem eigenen Thread, der
  Datenexport und der Verfall laufen währenddessen weiter (`spring.task.scheduling.pool.size`). Reagiert der Thread
  nicht auf den Abbruch, steht *„Der Lese-Thread des Kontoimports reagiert nicht und wird ersetzt.“* im Log; hängen
  zwei, liest der Job nichts, bis einer endet. Kommt das bei normalen Kontoauszügen vor, ist das Zeitlimit zu knapp
  oder das Backend hat zu wenig CPU.

## Personenbezogene Daten

Welche personenbezogenen Daten eine Instanz speichert, wann sie gelöscht werden und wo ihre Secrets stehen. Das ist
die Grundlage für die Datenschutzerklärung in `instanz.json`; verantwortlich ist der Betreiber. Was der Code
dafür einhält, steht unter [Logs](entwicklung.md#logs).

| Ort | Daten | Gelöscht | Abschnitt |
|-----|-------|----------|-----------|
| Keycloak (Datenbank `keycloak`) | E-Mail, Vorname, Name, Passwort-Hash, Sitzungen. Anmelde- und Admin-Ereignisse nicht: Der Realm-Import schaltet sie nicht ein, Standard ist aus | mit dem Konto (Admin API), sonst nie | [Konto löschen](#konto-löschen) |
| App-Datenbank `nutzer`, `nutzer_komponente` | nur Keycloak-ID, `angelegt_am`, Sprache und Format und die gewählten Komponenten | mit dem Konto | [Konto löschen](#konto-löschen) |
| App-Datenbank `nutzer_datenexport` | Keycloak-ID, Stand und Zeitpunkte des letzten [Datenexports](#datenexport), ohne E-Mail-Adresse und ohne die Daten selbst | mit dem Konto | [Datenexport](#datenexport) |
| App-Datenbank `haushalt_mitglied` | Zuordnung Keycloak-ID ↔ Haushalt | mit dem Konto | [Konto löschen](#konto-löschen) |
| App-Datenbank, Fachdaten (`haushalt`, `kategorie`, `vertrag*`) | gehören dem Haushalt: Name des Haushalts, der Kategorienkatalog mit den Namen eigener Kategorien, Verträge mit Anbieter, Bezeichnung, Vertragsnummer, Notiz und Beträgen; Audit-Spalten `angelegt_von`, `geaendert_von` mit Keycloak-ID | mit dem Haushalt, wenn sein letztes Mitglied das Konto löscht; Verträge und Kategorien auch einzeln, sobald ein Mitglied sie löscht | [Datenmodell](datenmodell.md), [API](api.md#konto-löschen) |
| App-Datenbank, Bankkonten (`bankkonto`, `bankkonto_saldo`, `buchung*`) | gehören dem Haushalt: IBAN, Bank, Kontoname, Kontotyp, Währung und Zinssatz; der Inhaber als Keycloak-ID (`inhaber_nutzer_id`; seinen Vornamen für die anderen Mitglieder liest das Backend je Anfrage aus Keycloak und speichert ihn nicht), ob das Konto privat ist; die Salden; je Buchung Datum, Betrag, Name, Name laut Bank und Verwendungszweck, aus dem Auszug Buchungstext, Mandat, Referenz und IBAN der Gegenseite, die Kategorie und wer sie gesetzt hat, bei einer zusammengeführten auch Tag, Name und Verwendungszweck von Hand (daraus lässt sich ablesen, wo jemand einkauft, was er verdient und wem er Geld schickt; Mandat und IBAN der Gegenseite nennen auch Verträge und Konten Dritter); Audit-Spalten wie oben. Private Konten und ihre Buchungen sieht nur der Inhaber, auch im Datenexport | mit dem Bankkonto; wenn ein Mitglied sein Konto löscht, alle Bankkonten, deren Inhaber es ist, private und sichtbare (gemeinsame bleiben); mit dem Haushalt, wenn sein letztes Mitglied das Konto löscht | [Finanzen](api/finanzen.md#sichtbarkeit) |
| App-Datenbank, Kontoimporte (`kontoimport*`, `kontoauszug*`) | gehören dem Haushalt: die hochgeladenen Dateien (Kontoauszüge mit IBAN, Name des Kontoinhabers, Buchungen), ihr Dateiname und daraus gelesen IBAN, Salden und Buchungen wie bei `buchung`; wer das Lesen gestartet hat (Keycloak-ID); der Kontostand, den der Nutzer in der Vorschau eingegeben hat; wann der Import übernommen wurde. Bis zur Übernahme nicht im Datenexport, weil es ein Zwischenstand ist; danach Dateiname und Zeitraum der Auszüge (`kontoauszuege`) | Dateien und Gelesenes bei der Übernahme, beim Verwerfen, 7 Tage nach der letzten Änderung eines unbestätigten Imports, mit dem Bankkonto (auch wenn sein Inhaber sein Konto löscht) oder dem Haushalt. Nach der [Übernahme](api/finanzen.md#import-übernehmen) bleiben Dateinamen, Zeiträume und Salden der Auszüge sowie Buchungen; die Salden stehen in `bankkonto_saldo`. [Import löschen](api/finanzen.md#import-löschen) entfernt den Import mit Dateinamen, Zeiträumen, Salden und den Buchungen, die in keinem anderen stehen | [Kontoimport](#kontoimport) |
| App-Datenbank `spring_session*` | Session: `principal_name` ist die Keycloak-ID; dazu die Anmeldung mit dem ID-Token (Name, E-Mail) und der Refresh Token von Keycloak | bei Abmeldung, bei Ablauf (das Backend löscht abgelaufene Sessions selbst), beim Konto löschen nur die Session, die löscht | [Sitzungsdauer](#sitzungsdauer) |
| Logs des Backends | keine personenbezogenen Daten, Nutzer nur per Keycloak-ID | Sache des Betreibers (`podman compose logs`) | [Logs](entwicklung.md#logs) |
| Logs von Frontend (nginx) und Keycloak | u.&nbsp;a. IP-Adressen | noch nicht festgelegt (#83) | – |
| Mailserver des Betreibers | E-Mail-Adresse des Empfängers und Inhalt der Mail, beim [Datenexport](#datenexport) also alle Daten des Nutzers und seines Haushalts; das Backend speichert verschickte Mails nicht | Sache des Betreibers und seines Anbieters | [Mailversand](#mailversand) |
| Sicherungen (`pg_dumpall`, `sicherungen/` und vor jedem Update) | alles aus beiden Datenbanken, auch Passwort-Hashes und Sessions, auch hochgeladene Kontoauszüge, die in der App schon verfallen sind; ein gelöschtes Konto bleibt darin, bis die Sicherung gelöscht wird | tägliche nach `SICHERUNG_TAGE` Tagen (Standard 14), die vor einem Update und Kopien an anderen Orten Sache des Betreibers | [Sicherung](#sicherung), [Update](#update) |
| Browser | Cookies `SESSION` und `XSRF-TOKEN` | bei Abmeldung bzw. Ablauf | [API](api.md#anmeldung-und-zugriffsschutz) |
| `instanz.json` | Angaben des Betreibers für Impressum und Datenschutz | – | [Frontend](https://github.com/bjoernb94/Haushaltsbuch-Frontend/blob/main/docs/betrieb.md#angaben-des-betreibers) |
| EZB | keine: Die Abrufe der Wechselkurse enthalten keine Nutzerdaten, die EZB sieht nur den Server | – | [Wechselkurse](#wechselkurse) |

### Was nicht aufgeräumt wird

- Nutzer ohne Haushalt (Schritt 2 der Registrierung nie abgeschlossen) bleiben samt Konto in Keycloak, siehe
  [Konten und Registrierung](#konten-und-registrierung).
- Konten, die nach einem Fehler nur in Keycloak existieren, bleiben, bis der Support sie löscht, siehe
  [Konten und Registrierung](#konten-und-registrierung) und [Konto löschen](#konto-löschen).
- Andere Sessions eines gelöschten Kontos (z.&nbsp;B. auf einem zweiten Gerät) behalten ID-Token und Zugriff auf die
  Fachdaten bis zur nächsten Erneuerung bei Keycloak, siehe [API](api.md#konto-löschen).
- Die Keycloak-ID eines gelöschten Mitglieds bleibt in den Audit-Spalten, solange der Haushalt mit anderen Mitgliedern
  besteht; nach dem Löschen in Keycloak lässt sie sich keiner Person mehr zuordnen
  ([#277](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/277)).

### Secrets

Die Secrets einer Instanz stehen nur in der `.env` des Betriebspakets ([Betrieb per Compose](#betrieb-per-compose)):

| Variable                  | Wofür                                                                      |
|---------------------------|----------------------------------------------------------------------------|
| `POSTGRES_PASSWORD`       | Benutzer `haushaltsbuch` der App-Datenbank, zugleich Superuser von PostgreSQL |
| `KEYCLOAK_DB_PASSWORD`    | Benutzer `keycloak` der Datenbank `keycloak`                                |
| `KEYCLOAK_ADMIN_PASSWORD` | Bootstrap-Admin `admin` von Keycloak                                         |
| `KEYCLOAK_CLIENT_SECRET`  | Client `haushaltsbuch-backend`, mit dem das Backend Keycloak aufruft        |
| `MAIL_PASSWORD`           | SMTP-Zugang des Backends (Benutzer `MAIL_USERNAME`)                         |

- `.env` nur für den Betreiber lesbar machen: `chmod 600 .env`.
- `KEYCLOAK_CLIENT_SECRET` wirkt in Keycloak nur beim ersten Start (Realm-Import). Danach lässt es sich nur noch in
  Keycloak ändern (Client `haushaltsbuch-backend` → *Credentials*), und dann muss `.env` denselben Wert bekommen.
- Sicherungen enthalten Passwort-Hashes und alle Fachdaten; sie gehören genauso geschützt wie `.env`.
- Defaults wie `dev-secret` oder `admin` gibt es nur in der lokalen `compose.yaml` ([Docker Compose](#docker-compose))
  und im Profil `dev` ([Konfiguration](#konfiguration)); das Betriebspaket und das Profil `prod` haben keine.

### Offene Punkte

- [#52](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/52): E-Mail-Adresse bei der Registrierung bestätigen;
  bis dahin kann ein [Datenexport](#datenexport) an ein fremdes Postfach gehen
- [#83](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/83): Aufbewahrung der Server-Logs mit IP-Adressen
- [#277](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/277): Keycloak-ID gelöschter Mitglieder aus den
  Audit-Spalten entfernen

## Systemstatus

Format für die SPA siehe [API](api.md#systemstatus).

`keycloak` prüft das OIDC-Discovery-Dokument des Realms (Timeout 2&nbsp;s) und merkt sich das
Ergebnis 10&nbsp;s, damit der öffentliche Endpunkt Keycloak nicht mit Anfragen belastet. Ist er `DOWN`, erreicht
das Backend Keycloak nicht: Läuft der Container (`podman compose ps`, Grund in `podman compose logs keycloak`) und
zeigt `KEYCLOAK_ISSUER_URI` auf den Realm ([Konfiguration](#konfiguration))? Da `keycloak` auch in
`/actuator/health` eingeht, sollten Container-Healthchecks die Probes `liveness`/`readiness`
verwenden, sonst wird das Backend bei einem Keycloak-Ausfall neu gestartet. Das Betriebspaket prüft `readiness` mit
dem Tiny Health Checker im Image (`/workspace/health-check`, das Image hat weder Shell noch `curl`);
`podman compose ps` zeigt das Backend dann als `healthy`. Dasselbe gilt für den Indikator `ezb`
(Stand der Wechselkurse, Gruppe `wechselkurse`, siehe [API](api.md#wechselkurse)): Er ist `DOWN`, wenn der letzte
Abruf bei der EZB scheiterte, und damit auch `/actuator/health`, obwohl außer der Umrechnung alles funktioniert.
Der Mailserver geht nirgends ein ([Mailversand](#mailversand)).

## Fehlerbilder

Einstieg nach Symptom, für Betrieb und Entwicklung: Die Tabelle nennt nur die Ursache, Lösung und Hintergrund stehen
im verlinkten Abschnitt. Meldungen sind wörtlich zitiert („…“ steht für eingesetzte Werte), damit man nach ihnen
suchen kann. Wer ein neues Fehlerbild dokumentiert, schreibt die Lösung in den passenden Abschnitt und ergänzt hier
eine Zeile.

**Tests und lokale Umgebung**

| Symptom | Ursache | Abschnitt |
|---------|---------|-----------|
| Tests: „Could not find a valid Docker environment“ | Testcontainers findet den Podman-Socket nicht | [README, Hinweis für Podman](../README.md#hinweis-für-podman) |
| Ryuk-Container von Testcontainers startet nicht | rootless Podman | [README, Hinweis für Podman](../README.md#hinweis-für-podman) |
| `./mvnw spring-boot:build-image` scheitert | rootless Podman braucht `-Dimage.podman=true` | [README, Hinweis für Podman](../README.md#hinweis-für-podman) |
| PostgreSQL aus `compose.yaml` startet nicht, Port 5432 belegt | andere PostgreSQL-Instanz auf dem Port | [Docker Compose](#docker-compose) (`POSTGRES_PORT`) |
| Keycloak startet nicht, Datenbank `keycloak` fehlt | bestehendes Volume aus der Zeit vor dem Init-Skript | [Docker Compose](#docker-compose) |
| `/actuator/info` ohne Version und Commit | Start aus IntelliJ ohne `generate-resources` | [entwicklung.md, IntelliJ Run Configurations](entwicklung.md#intellij-run-configurations) |
| CI: „docs/module, docs/architektur.md (Moduldiagramm), docs/openapi.json oder docs/datenmodell.md ist nicht aktuell.“ | erzeugte Doku nicht neu erzeugt oder nicht committet | [entwicklung.md, Skripte für den Ablauf](entwicklung.md#skripte-für-den-ablauf) (`alles-pruefen.sh`) |
| `DokuTests` rot: „…: Link `…` zeigt auf keine Datei“, „Anker `#…` fehlt in …“, „`…` ist weder Paket noch Klasse noch Spalte“ | Doku passt nicht mehr zum Code (umbenannt, verschoben, Überschrift geändert) | [entwicklung.md, Build und Tests](entwicklung.md#build-und-tests) |
| `OpenApiExportTests` rot: Tabelle „Endpunkte“ oder Tabelle der Fachmodule in docs/api.md | Endpunkt oder Fachmodul nicht in [api.md](api.md) eingetragen | [entwicklung.md, Build und Tests](entwicklung.md#build-und-tests) |
| CI rot, Ursache unklar | | [entwicklung.md, Skripte für den Ablauf](entwicklung.md#skripte-für-den-ablauf) (`ci-fehler.sh`) |

**Start und Update**

| Symptom | Ursache | Abschnitt |
|---------|---------|-----------|
| Compose bricht ab: „… in .env setzen“ | Pflichtangabe fehlt in `.env` | [Betrieb per Compose](#betrieb-per-compose) (Schritt 1), [Update](#update) (Schritt 4) |
| Caddy startet nicht, „rootlessport cannot expose privileged port 443“ | rootless Podman, Port unter 1024 | [HTTPS](#https) (Ports) |
| Browser warnt vor dem Zertifikat („nicht sicher“, `NET::ERR_CERT_AUTHORITY_INVALID`) | `HAUSHALTSBUCH_TLS=internal`, Root-Zertifikat auf dem Gerät fehlt | [HTTPS](#https) |
| Kein Zertifikat von Let's Encrypt, im Log von Caddy „challenge failed“ | Domain zeigt nicht auf den Rechner oder Port 80 von außen nicht erreichbar | [HTTPS](#https) |
| Frontend startet nicht, Backend bleibt `starting` oder `unhealthy` | Backend nicht bereit, meist eine Migration | [Update](#update) (Schritt 7), `podman compose logs backend` |
| PostgreSQL wird nie `healthy`, „write to /proc/self/oom_score_adj: Permission denied“ | rootless Podman älter als 6.2.1 | [Betrieb per Compose](#betrieb-per-compose) (Schritt 3) |
| Backend startet nicht, „Could not resolve placeholder 'MAIL_…'“ | Angabe zum Mailserver fehlt | [Mailversand](#mailversand) |
| Backend startet nicht, „… threw exception with message: Local address contains control or whitespace“ | `MAIL_ABSENDER` als `Name adresse` ohne spitze Klammern | [Mailversand](#mailversand), [Update](#update) (`update.sh` prüft das) |
| Backend startet nach einem Update nicht | meist eine Migration, die bewusst abbricht | [Update](#update) (Schritt 7) |
| Erste Anmeldungen und Registrierungen nach einem Update mit 500 | PostgreSQL neu gestartet, Keycloak hält tote Verbindungen | [Update](#update) (Schritt 6) |
| Nach einem Update alle abgemeldet, „Session-Attribut nicht lesbar, Session gilt als abgemeldet: …“ | gespeicherte Sessions nicht mehr lesbar | [Sitzungsdauer](#sitzungsdauer) |

**Anmeldung und Registrierung**

| Symptom | Ursache | Abschnitt |
|---------|---------|-----------|
| Registrierung mit 500, `invalid_scope` im Log | Client-Scope `kc-admin-api` fehlt | [Scope `kc-admin-api` nachtragen](#scope-kc-admin-api-nachtragen) |
| Passwortrichtlinie und Registrierung mit 500, „Keycloak returned no password policy with rules for the realm.“ | Rolle `view-realm` fehlt oder Realm ohne Passwortrichtlinie | [Rolle `view-realm` nachtragen](#rolle-view-realm-nachtragen) |
| Anmeldung mit 500, „Keycloak returned no ssoSessionMaxLifespan for the realm.“ | Rolle `view-realm` fehlt | [Sitzungsdauer](#sitzungsdauer), [Rolle `view-realm` nachtragen](#rolle-view-realm-nachtragen) |
| 503 `KEYCLOAK_NICHT_ERREICHBAR`, „Keycloak nicht erreichbar bei …“ | Keycloak antwortet nicht innerhalb der Timeouts | [Konfiguration](#konfiguration) |
| Anmeldung mit 403 `KONTO_UNVOLLSTAENDIG`, „Konto … ist im Backend nicht registriert, Anmeldung abgewiesen.“ | Konto nur in Keycloak, ohne Nutzer im Backend | [Konten und Registrierung](#konten-und-registrierung) |
| „Konto … konnte nicht gelöscht werden und muss manuell entfernt werden.“ | Registrierung gescheitert, Konto blieb in Keycloak | [Konten und Registrierung](#konten-und-registrierung) |
| „Konto … konnte nach dem Löschen der Daten nicht in Keycloak gelöscht werden und muss manuell entfernt werden.“ | Konto gelöscht, Löschen in Keycloak gescheitert | [Konto löschen](#konto-löschen) |
| Anmeldung mit 403 `ANMELDUNG_NICHT_EINGERICHTET` | offener Pflichtschritt in Keycloak | [Keycloak einrichten](#keycloak-einrichten) (Schritt 9) |
| Anmeldung mit 403 `CSRF_TOKEN_UNGUELTIG`, nur in prod | Anwendung über HTTP aufgerufen, oder der Reverse Proxy meldet `http` (`X-Forwarded-Proto`) | [Reverse Proxy](#reverse-proxy) |

**Laufzeit**

| Symptom | Ursache | Abschnitt |
|---------|---------|-----------|
| Systemstatus `keycloak` ist `DOWN` | Backend erreicht Keycloak nicht | [Systemstatus](#systemstatus) |
| Nutzer meldet einen unerwarteten Fehler mit Trace-ID | Details nur im Log | [Logs](#logs) |
| Backend-Container wird bei Ausfall von Keycloak oder der EZB neu gestartet | Healthcheck auf `/actuator/health` statt auf die Probes | [Systemstatus](#systemstatus) |
| Kontoimport lässt eine Datei aus, „Datei … des Kontoimports … ausgelassen (…): …“ | die Meldung dahinter nennt den Grund; bei `NICHT_LESBAR` meist eine Lücke im Leser der Bibliothek | [Kontoimport](#kontoimport) |
| „Datenexport für Konto … gescheitert.“ | Keycloak oder Mailserver antwortet nicht, oder die Mail wurde abgelehnt | [Datenexport](#datenexport) |
| „Mail could not be sent: …“ | Mailserver nicht erreichbar, Zugang falsch oder Mail abgelehnt | [Mailversand](#mailversand) |
| Summen `unvollstaendig`, `ezb` ist `DOWN`, „Wechselkurse der EZB für … nicht abrufbar, …“ | kein Zugriff auf `data-api.ecb.europa.eu` | [Wechselkurse](#wechselkurse) |
