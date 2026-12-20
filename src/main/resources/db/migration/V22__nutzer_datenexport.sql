-- Aufträge für den Datenexport per Mail (#82, ADR 0041), höchstens einer je Nutzer: Ein neuer ersetzt den alten. Ohne
-- E-Mail-Adresse, die liest der Job bei jedem Versuch aus Keycloak. "Konto löschen" entfernt den Auftrag mit dem Nutzer.
CREATE TABLE nutzer_datenexport (
    nutzer_id            UUID PRIMARY KEY REFERENCES nutzer (id) ON DELETE CASCADE,
    status               VARCHAR(40) NOT NULL,
    angefordert_am       TIMESTAMPTZ NOT NULL,
    versuche             INTEGER     NOT NULL,
    naechster_versuch_am TIMESTAMPTZ NOT NULL,
    versendet_am         TIMESTAMPTZ
);
