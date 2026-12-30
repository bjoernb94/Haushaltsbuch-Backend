#!/usr/bin/env bash
# Packt alles für den Betrieb per Compose in target/haushaltsbuch-<version>.tar.gz: compose.yaml,
# .env.beispiel, update.sh, Caddyfile, das Skript der Sicherung, Realm-Import und das Init-Skript der Datenbank. Der Release-Workflow hängt das Archiv
# ans Release; zum Ausprobieren liegt der Ordner daneben in target/haushaltsbuch-<version>/.
set -euo pipefail

version=${1:?Version angeben, z. B. 0.1.0}
cd "$(dirname "$0")/.."
ziel="target/haushaltsbuch-$version"

rm -rf "$ziel" "$ziel.tar.gz"
mkdir -p "$ziel/keycloak/import" "$ziel/postgres/init" "$ziel/caddy" "$ziel/sicherung" "$ziel/sicherungen"
cp betrieb/compose.yaml betrieb/.env.beispiel betrieb/update.sh "$ziel/"
cp betrieb/caddy/Caddyfile "$ziel/caddy/"
cp -p betrieb/sicherung/sicherung.sh "$ziel/sicherung/"
# Die Sicherungen enthalten alle Daten: Verzeichnis nur für den Betreiber.
chmod 700 "$ziel/sicherungen"
cp docker/keycloak/import/*.json "$ziel/keycloak/import/"
cp docker/postgres/init/* "$ziel/postgres/init/"
tar -czf "$ziel.tar.gz" -C target "haushaltsbuch-$version"
echo "$ziel.tar.gz"
