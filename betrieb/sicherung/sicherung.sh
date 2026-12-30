#!/bin/sh
# Tägliche Sicherung beider Datenbanken (App und Keycloak) nach /sicherungen, im Betriebspaket ./sicherungen
# (docs/betrieb.md, „Sicherung“). Läuft im Container sicherung mit dem Image von PostgreSQL: die erste Sicherung
# beim Start, danach alle 24 Stunden. Hebt SICHERUNG_TAGE Tage auf (Standard 14), ältere löscht es.
# Die Dateien enthalten Passwort-Hashes und alle Fachdaten: nur für den Betreiber lesbar.
set -eu

tage=${SICHERUNG_TAGE:-14}
case "$tage" in
  '' | *[!0-9]*)
    echo "SICHERUNG_TAGE=$tage ist keine Zahl." >&2
    exit 1
    ;;
esac
umask 077

until pg_isready -q -h postgres -U haushaltsbuch -d haushaltsbuch; do
  sleep 5
done

while true; do
  datei="/sicherungen/haushaltsbuch-$(date +%Y%m%d-%H%M%S).sql.gz"
  # Erst bei vollständigem Dump umbenennen: Eine abgebrochene Sicherung bleibt als .teil liegen und ersetzt keine.
  if pg_dumpall -h postgres -U haushaltsbuch | gzip >"$datei.teil" \
    && gzip -dc "$datei.teil" | tail -n 5 | grep -q 'database cluster dump complete'; then
    mv "$datei.teil" "$datei"
    echo "Sicherung $(basename "$datei") ($(wc -c <"$datei" | tr -d ' ') Bytes)."
    find /sicherungen -name 'haushaltsbuch-*.sql.gz' -mtime +"$((tage - 1))" -delete
  else
    echo "Sicherung fehlgeschlagen, Rest liegt in $(basename "$datei").teil." >&2
  fi
  sleep 86400
done
