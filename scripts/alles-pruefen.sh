#!/usr/bin/env bash
# Alle Prüfungen der CI lokal, vor dem Melden einer Änderung: ./mvnw verify und danach, ob die erzeugte
# Doku (docs/module, docs/architektur.md, docs/openapi.json, docs/datenmodell.md) committet ist. Zeigt am Ende eine Übersicht
# mit den fehlgeschlagenen Tests; die vollständige Ausgabe liegt in target/pruefen/verify.log.
#
# Aufruf: scripts/alles-pruefen.sh [-- <maven-argumente>]
#   -- <maven-argumente>   zusätzlich an ./mvnw verify, z. B. -- -Dtest='Vertrag*' -Dsurefire.failIfNoSpecifiedTests=false
#
# Setzt JAVA_HOME (~/.jdks/graalvm-jdk-25, unter macOS /usr/libexec/java_home -v 25) und unter Linux
# DOCKER_HOST (Podman-Socket), wenn sie fehlen. Läuft auch mit der Bash 3.2 von macOS.
set -uo pipefail

ORDNER=$(cd "$(dirname "$0")/.." && pwd)
LOGS="$ORDNER/target/pruefen"
ERZEUGT=(docs/module docs/architektur.md docs/openapi.json docs/datenmodell.md)
MAVEN=()

while [ $# -gt 0 ]; do
  case "$1" in
    --)
      shift
      MAVEN=("$@")
      break
      ;;
    -h | --help)
      sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Unbekanntes Argument: $1 (Maven-Argumente nach --)" >&2
      exit 2
      ;;
  esac
  shift
done

cd "$ORDNER" || exit 2

if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/.jdks/graalvm-jdk-25" ]; then
  export JAVA_HOME="$HOME/.jdks/graalvm-jdk-25"
fi
if [ -z "${JAVA_HOME:-}" ] && [ -x /usr/libexec/java_home ] && /usr/libexec/java_home -v 25 >/dev/null 2>&1; then
  JAVA_HOME=$(/usr/libexec/java_home -v 25)
  export JAVA_HOME
fi
if [ -z "${JAVA_HOME:-}" ] && ! command -v java >/dev/null; then
  echo 'Kein JDK: JAVA_HOME setzen (JDK 25).' >&2
  exit 2
fi
PODMAN="/run/user/$(id -u)/podman/podman.sock"
if [ -z "${DOCKER_HOST:-}" ] && [ -S "$PODMAN" ]; then
  export DOCKER_HOST="unix://$PODMAN"
fi
# Unter macOS legt podman-mac-helper /var/run/docker.sock an; das findet Testcontainers von selbst.
if [ -z "${DOCKER_HOST:-}" ] && [ ! -S /var/run/docker.sock ]; then
  if [ "$(uname)" = Darwin ]; then
    echo 'Kein Container-Socket für Testcontainers: podman machine start, einmalig sudo podman-mac-helper install' >&2
  else
    echo 'Kein Container-Socket für Testcontainers: systemctl --user start podman.socket' >&2
  fi
  exit 2
fi

# Erzeugte Doku vorher schon geändert? Dann ist der Vergleich danach nicht aussagekräftig.
vorher=$(git status --porcelain -- "${ERZEUGT[@]}")

rm -rf "$LOGS" target/surefire-reports
mkdir -p "$LOGS"
NAMEN=()
ERGEBNISSE=()
ZUSAMMENFASSUNGEN=()
FEHLER=0

ergebnis() {
  NAMEN+=("$1")
  ERGEBNISSE+=("$2")
  ZUSAMMENFASSUNGEN+=("$3")
  [[ "$2" == FEHLER* ]] && FEHLER=1
}

printf '▶ %-8s %s\n' verify "./mvnw -B verify ${MAVEN[*]:-}"
beginn=$SECONDS
# ${MAVEN[@]+…}: Ein leeres Array gilt in Bash 3.2 (macOS) unter set -u als ungesetzt.
./mvnw -B verify ${MAVEN[@]+"${MAVEN[@]}"} >"$LOGS/verify.log" 2>&1
status=$?
dauer=$((SECONDS - beginn))
tests=$(grep -E '^\[(INFO|WARNING|ERROR)\] Tests run: [0-9]+, Failures' "$LOGS/verify.log" | tail -1 |
  sed -E 's/^\[[A-Z]+\] //')
if [ $status -eq 0 ]; then
  ergebnis verify "ok (${dauer}s)" "$tests"
else
  grund=$(grep -m1 -E '^\[ERROR\] Failed to execute goal|^\[ERROR\] COMPILATION ERROR' "$LOGS/verify.log" |
    sed -E 's/^\[ERROR\] //' | cut -c1-120)
  ergebnis verify "FEHLER (${dauer}s)" "${tests:-$grund}"
fi

printf '▶ %-8s %s\n' doku "erzeugte Doku committet"
nachher=$(git status --porcelain -- "${ERZEUGT[@]}")
if [ -z "$nachher" ]; then
  ergebnis doku ok 'docs/module, architektur.md, openapi.json, datenmodell.md aktuell'
elif [ -n "$vorher" ]; then
  ergebnis doku FEHLER "schon vorher geändert, nicht committet: $(echo "$nachher" | awk '{print $2}' | paste -sd ' ' -)"
else
  ergebnis doku FEHLER "neu erzeugt, mit committen: $(echo "$nachher" | awk '{print $2}' | paste -sd ' ' -)"
fi

echo
printf '%-8s %-14s %s\n' 'Schritt' 'Ergebnis' 'Zusammenfassung'
for i in "${!NAMEN[@]}"; do
  printf '%-8s %-14s %s\n' "${NAMEN[$i]}" "${ERGEBNISSE[$i]}" "${ZUSAMMENFASSUNGEN[$i]}"
done

# Fehlgeschlagene Tests mit der ersten Zeile ihrer Meldung, aus den Surefire-Berichten.
python3 -I - "$ORDNER/target/surefire-reports" <<'ENDE_PYTHON'
import glob, os, sys, xml.etree.ElementTree as ET
zeilen = []
for datei in sorted(glob.glob(os.path.join(sys.argv[1], "TEST-*.xml"))):
    for fall in ET.parse(datei).getroot().iter("testcase"):
        for art in ("failure", "error"):
            for fehler in fall.findall(art):
                meldung = " ".join((fehler.get("message") or fehler.get("type") or art).split())
                klasse = fall.get("classname", "").rsplit(".", 1)[-1]
                zeilen.append(f"  {klasse}#{fall.get('name')}: {meldung[:150]}")
if zeilen:
    print(f"\nFehlgeschlagene Tests ({len(zeilen)}):")
    print("\n".join(zeilen))
ENDE_PYTHON

echo "Log: $LOGS/verify.log"
exit $FEHLER
