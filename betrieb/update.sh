#!/usr/bin/env bash
# Aktualisiert eine Instanz aus dem Betriebspaket auf die Version dieses Pakets (docs/betrieb.md, „Update“):
# prüft .env und instanz.json, sichert die Datenbank, holt die Images, startet neu und prüft die Version.
# Bricht eine Prüfung ab, ist noch nichts geändert. Die Schritte aus den Release Notes bleiben von Hand.
#
# Aufruf, im Verzeichnis des neuen Pakets: ./update.sh [--von <bisheriges-verzeichnis>] [--nur-pruefen]
#   --von <verzeichnis>   bisheriges Paket: .env und instanz.json von dort übernehmen, wenn sie hier fehlen,
#                         und die Sicherung mit dessen compose.yaml anlegen
#   --nur-pruefen         nur .env, instanz.json und Podman prüfen, nichts ändern
#
# Compose-Aufruf: podman compose, ohne Podman docker compose; anders über die Variable COMPOSE.
set -euo pipefail

VON=''
NUR_PRUEFEN=false
while [ $# -gt 0 ]; do
  case "$1" in
    --von)
      VON=${2:?--von braucht ein Verzeichnis}
      shift
      ;;
    --nur-pruefen) NUR_PRUEFEN=true ;;
    -h | --help)
      sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Unbekanntes Argument: $1 (--help zeigt den Aufruf)" >&2
      exit 2
      ;;
  esac
  shift
done

cd "$(dirname "$0")"
PAKET=$(pwd)

fehler() {
  echo "FEHLER: $*" >&2
  exit 1
}
schritt() { printf '\n== %s\n' "$*"; }

if [ -n "$VON" ]; then
  [ -d "$VON" ] || fehler "Verzeichnis $VON gibt es nicht."
  VON=$(cd "$VON" && pwd)
  [ "$VON" != "$PAKET" ] || VON=''
fi

if [ -n "${COMPOSE:-}" ]; then
  # Absichtlich ohne Anführungszeichen: COMPOSE ist ein Befehl mit Argumenten, z. B. „docker compose“.
  # shellcheck disable=SC2206
  COMPOSE_BEFEHL=($COMPOSE)
elif command -v podman >/dev/null; then
  COMPOSE_BEFEHL=(podman compose)
elif command -v docker >/dev/null; then
  COMPOSE_BEFEHL=(docker compose)
else
  fehler 'Weder podman noch docker gefunden.'
fi
compose() { "${COMPOSE_BEFEHL[@]}" "$@"; }
command -v python3 >/dev/null || fehler 'python3 fehlt, das Skript prüft damit .env und instanz.json.'

schritt 'Dateien'
for datei in compose.yaml .env.beispiel; do
  [ -f "$datei" ] || fehler "$datei fehlt hier; das Skript läuft im entpackten Paket."
done
for datei in .env instanz.json; do
  if [ ! -f "$datei" ] && [ -n "$VON" ] && [ -f "$VON/$datei" ]; then
    cp -p "$VON/$datei" "$datei"
    echo "$datei aus $VON übernommen."
  fi
done
[ -f .env ] || fehler '.env fehlt: aus dem bisherigen Paket kopieren (--von) oder aus .env.beispiel anlegen.'
[ -f instanz.json ] || fehler 'instanz.json fehlt: aus dem bisherigen Paket kopieren (--von), Format im Frontend unter docs/betrieb.md, „Angaben des Betreibers“.'

schritt 'Prüfen: .env und instanz.json'
# Gibt bei Erfolg Adresse, HTTPS-Port und Version aus, getrennt durch Leerzeichen. Nicht in $( ), weil die Bash 3.2
# ein Here-Document darin falsch liest.
ERGEBNIS_DATEI=$(mktemp)
trap 'rm -f "$ERGEBNIS_DATEI"' EXIT
if ! python3 -I - "$PAKET" >"$ERGEBNIS_DATEI" <<'PY'
import json, re, sys
from pathlib import Path

paket = Path(sys.argv[1])
# Sprachen der Oberfläche, wie SPRACHEN in src/app/core/sprache/sprachen.ts des Frontends.
SPRACHEN = ("de", "en")
fehler, hinweise = [], []


def env_lesen(datei):
    werte = {}
    for zeile in datei.read_text(encoding="utf-8").splitlines():
        zeile = zeile.strip()
        if not zeile or zeile.startswith("#") or "=" not in zeile:
            continue
        name, wert = zeile.split("=", 1)
        name = name.strip()
        if name.startswith("export "):
            name = name[len("export "):].strip()
        wert = wert.strip()
        if len(wert) >= 2 and wert[0] == wert[-1] and wert[0] in "'\"":
            wert = wert[1:-1]
        else:
            wert = re.split(r"\s+#", wert, maxsplit=1)[0].strip()
        werte[name] = wert
    return werte


compose = (paket / "compose.yaml").read_text(encoding="utf-8")
pflicht = sorted(set(re.findall(r"\$\{(\w+):\?", compose)))
env = env_lesen(paket / ".env")
vorlage = env_lesen(paket / ".env.beispiel")

for name in pflicht:
    if not env.get(name):
        fehler.append(f".env: {name} fehlt oder ist leer (Pflicht, siehe .env.beispiel).")
for name in vorlage:
    if name not in pflicht and name not in env:
        hinweise.append(f".env: {name} fehlt, es gilt der Standard aus compose.yaml.")


def port(name, wert):
    if not re.fullmatch(r"\d{1,5}", wert) or not 0 < int(wert) < 65536:
        fehler.append(f".env: {name}={wert} ist kein Port.")
        return False
    return True


stage = env.get("HAUSHALTSBUCH_STAGE")
if stage and stage not in ("DEV", "PROD"):
    fehler.append(f".env: HAUSHALTSBUCH_STAGE ist {stage}, erlaubt sind DEV und PROD.")
https_port = env.get("HAUSHALTSBUCH_HTTPS_PORT") or "443"
port("HAUSHALTSBUCH_HTTPS_PORT", https_port)
port("HAUSHALTSBUCH_HTTP_PORT", env.get("HAUSHALTSBUCH_HTTP_PORT") or "80")
if "HAUSHALTSBUCH_PORT" in env:
    hinweise.append(
        ".env: HAUSHALTSBUCH_PORT gilt seit v0.4.0 nicht mehr; die Anwendung läuft über HTTPS, siehe "
        "HAUSHALTSBUCH_HTTPS_PORT und HAUSHALTSBUCH_HTTP_PORT (docs/betrieb.md, „HTTPS“)."
    )
adresse_app = env.get("HAUSHALTSBUCH_ADRESSE")
if adresse_app and not re.fullmatch(r"[A-Za-z0-9.\-]+|\[[0-9A-Fa-f:]+\]", adresse_app):
    fehler.append(
        f".env: HAUSHALTSBUCH_ADRESSE={adresse_app} ist kein Name und keine IP-Adresse "
        "(ohne https:// und ohne Port, z. B. haushaltsbuch.example.org oder 192.168.1.20)."
    )
tls = env.get("HAUSHALTSBUCH_TLS")
if tls and tls != "internal" and not re.fullmatch(r"[^\s<>@]+@[^\s<>@]+\.[^\s<>@]+", tls):
    fehler.append(f".env: HAUSHALTSBUCH_TLS ist {tls}, erlaubt sind internal und eine E-Mail-Adresse.")
mail_port = env.get("MAIL_PORT")
if mail_port and port("MAIL_PORT", mail_port) and mail_port == "465":
    fehler.append(".env: MAIL_PORT=465 geht nicht, das Backend braucht STARTTLS (meist Port 587).")
absender = env.get("MAIL_ABSENDER")
if absender:
    adresse = r"[^\s<>@]+@[^\s<>@]+\.[^\s<>@]+"
    if not re.fullmatch(adresse, absender) and not re.fullmatch(r"[^<>]*<" + adresse + ">", absender):
        fehler.append(
            f".env: MAIL_ABSENDER={absender} ist keine Adresse. Erlaubt sind adresse@example.org und "
            "'Name <adresse@example.org>' (mit spitzen Klammern und in einfachen Anführungszeichen)."
        )
starttls = env.get("MAIL_STARTTLS_PFLICHT")
if starttls and starttls not in ("true", "false"):
    fehler.append(f".env: MAIL_STARTTLS_PFLICHT ist {starttls}, erlaubt sind true und false.")
elif starttls == "false":
    hinweise.append(".env: MAIL_STARTTLS_PFLICHT=false, Mails gehen womöglich unverschlüsselt; nur für Testinstanzen.")

# Wie pruefen() in src/app/core/instanz/instanz.service.ts des Frontends.
try:
    instanz = json.loads((paket / "instanz.json").read_text(encoding="utf-8"))
except ValueError as e:
    instanz = None
    fehler.append(f"instanz.json ist kein gültiges JSON: {e}")


def text(wert):
    return isinstance(wert, str) and wert.strip() != ""


if instanz is not None:
    if not isinstance(instanz, dict):
        fehler.append("instanz.json: Das JSON muss ein Objekt sein.")
        instanz = {}
    betreiber = instanz.get("betreiber")
    if not isinstance(betreiber, dict):
        betreiber = {}
    for feld in ("name", "email"):
        if not text(betreiber.get(feld)):
            fehler.append(f"instanz.json: betreiber.{feld} fehlt oder ist leer.")
    anschrift = betreiber.get("anschrift")
    if not (isinstance(anschrift, list) and anschrift and all(text(z) for z in anschrift)):
        fehler.append("instanz.json: betreiber.anschrift muss eine Liste mit Zeilen sein.")
    tage = instanz.get("logAufbewahrungTage")
    if not (isinstance(tage, int) and not isinstance(tage, bool) and tage > 0):
        fehler.append("instanz.json: logAufbewahrungTage muss eine ganze Zahl über 0 sein.")
    stand = instanz.get("stand")
    if not (isinstance(stand, str) and re.fullmatch(r"\d{4}-\d{2}-\d{2}", stand)):
        fehler.append("instanz.json: stand muss ein Datum wie 2026-11-08 sein.")
    if "rechtsgrundlage" in instanz or "speicherort" in instanz:
        fehler.append("instanz.json: rechtsgrundlage und speicherort stehen seit v0.3.1 je Sprache unter texte.")
    texte = instanz.get("texte")
    if not isinstance(texte, dict):
        texte = {}
    for sprache in SPRACHEN:
        eintrag = texte.get(sprache)
        if not isinstance(eintrag, dict):
            eintrag = {}
        for feld in ("rechtsgrundlage", "speicherort"):
            if not text(eintrag.get(feld)):
                fehler.append(f"instanz.json: texte.{sprache}.{feld} fehlt oder ist leer.")
    quellcode = instanz.get("quellcode")
    if isinstance(quellcode, dict):
        for name, wert in quellcode.items():
            if not (text(wert) and re.match(r"https?://", wert)):
                hinweise.append(f"instanz.json: quellcode.{name} ist kein http(s)-Link und wird nicht verwendet.")

versionen = dict(re.findall(r"haushaltsbuch-(backend|frontend):([\w.\-]+)", compose))
if len(versionen) < 2:
    fehler.append("compose.yaml: Images von Backend und Frontend nicht gefunden.")
elif versionen["backend"] != versionen["frontend"]:
    fehler.append(f"compose.yaml: Backend {versionen['backend']} und Frontend {versionen['frontend']} passen nicht zusammen.")

for h in hinweise:
    print(f"Hinweis: {h}", file=sys.stderr)
for f in fehler:
    print(f"FEHLER: {f}", file=sys.stderr)
if fehler:
    sys.exit(1)
print(adresse_app, https_port, versionen["backend"])
PY
then
  fehler 'Prüfung nicht bestanden, nichts geändert.'
fi
read -r ADRESSE PORT VERSION <"$ERGEBNIS_DATEI"
if [ "$PORT" = 443 ]; then
  URL="https://$ADRESSE"
else
  URL="https://$ADRESSE:$PORT"
fi
echo "In Ordnung. Ziel: Version $VERSION unter $URL."

if [ "${COMPOSE_BEFEHL[0]}" = podman ]; then
  PODMAN_VERSION=$(podman version --format '{{.Client.Version}}' 2>/dev/null || echo 0)
  if [ "$(podman info --format '{{.Host.Security.Rootless}}' 2>/dev/null || echo false)" = true ]; then
    # Rootless braucht 6.2.1, sonst scheitert jedes exec an oom_score_adj (#133).
    kleiner=$(printf '%s\n%s\n' "$PODMAN_VERSION" 6.2.1 | sort -t. -k1,1n -k2,2n -k3,3n | head -1)
    if [ "$kleiner" != 6.2.1 ]; then
      fehler "Rootless Podman $PODMAN_VERSION ist zu alt, nötig ist 6.2.1 (docs/betrieb.md, „Betrieb per Compose“)."
    fi
  fi
  echo "Podman $PODMAN_VERSION."
fi

if [ "$NUR_PRUEFEN" = true ]; then
  echo
  echo 'Nur geprüft, nichts geändert.'
  exit 0
fi

schritt 'Datenbank sichern'
# Die Sicherung enthält Passwort-Hashes und Sitzungen: nur für den Betreiber lesbar.
umask 077
SICHERUNG="$PAKET/sicherung-vor-$VERSION-$(date +%Y%m%d-%H%M%S).sql"
# Mit dem bisherigen Paket, damit die Sicherung aus der alten PostgreSQL-Version stammt.
SICHERN_IN=${VON:-$PAKET}
(
  cd "$SICHERN_IN"
  compose up -d postgres
  bereit=false
  for _ in $(seq 60); do
    if compose exec -T postgres pg_isready -q -U haushaltsbuch -d haushaltsbuch 2>/dev/null; then
      bereit=true
      break
    fi
    sleep 2
  done
  [ "$bereit" = true ] || fehler 'PostgreSQL wird nicht bereit; compose logs postgres zeigt, warum.'
  compose exec -T postgres pg_dumpall -U haushaltsbuch >"$SICHERUNG.teil"
)
if ! tail -n 5 "$SICHERUNG.teil" | grep -q 'database cluster dump complete'; then
  fehler "Sicherung unvollständig, liegt in $SICHERUNG.teil; nichts aktualisiert."
fi
mv "$SICHERUNG.teil" "$SICHERUNG"
echo "$SICHERUNG ($(wc -c <"$SICHERUNG" | tr -d ' ') Bytes)"

schritt 'Images holen und starten'
compose pull
POSTGRES_VORHER=$(compose ps -q postgres 2>/dev/null || true)
KEYCLOAK_VORHER=$(compose ps -q keycloak 2>/dev/null || true)
compose up -d
POSTGRES_NACHHER=$(compose ps -q postgres 2>/dev/null || true)
KEYCLOAK_NACHHER=$(compose ps -q keycloak 2>/dev/null || true)
if [ "$POSTGRES_VORHER" != "$POSTGRES_NACHHER" ] && [ -n "$KEYCLOAK_VORHER" ] \
  && [ "$KEYCLOAK_VORHER" = "$KEYCLOAK_NACHHER" ]; then
  # Keycloak hielte sonst die beendeten Verbindungen im Pool, erste Anmeldungen scheitern mit 500.
  echo 'PostgreSQL neu gestartet, Keycloak nicht: Keycloak neu starten.'
  compose restart keycloak
fi

schritt 'Prüfen: neue Version'
INFO=''
for _ in $(seq 60); do
  # Im internen Netz über das Frontend, unabhängig vom Zertifikat; das Image von Caddy hat wget.
  INFO=$(compose exec -T caddy wget -qO- http://frontend:8080/actuator/info 2>/dev/null || true)
  case "$INFO" in *"\"version\":\"$VERSION\""*) break ;; esac
  sleep 3
done
case "$INFO" in
  *"\"version\":\"$VERSION\""*)
    echo "Version $VERSION läuft unter $URL."
    echo "Sicherung: $SICHERUNG"
    ;;
  *)
    echo "Backend meldet nach 3 Minuten nicht Version $VERSION (Antwort: ${INFO:-keine}). Letzte Zeilen des Backends:" >&2
    compose logs --tail 40 backend >&2 || true
    echo >&2
    echo "Meist scheitert eine Migration bewusst (docs/betrieb.md, „Fehlerbilder“). Zurück auf die alte Version" >&2
    echo "geht nur über die Sicherung: $SICHERUNG" >&2
    exit 1
    ;;
esac
