-- Import-Vorschau (#324): Auswahl des Nutzers bei Dubletten und nicht gefundenen Buchungen, bis zur Übernahme oder zum
-- Verwerfen. Fehlt eine Zeile, gilt die Voreinstellung. Anders als die Antwort zum Kontostand bleibt die Auswahl,
-- wenn Dateien dazukommen; mit einer entfernten Datei verschwindet ihre.

-- Je Datei die Auswahl für alle ihre Dubletten: ZUSAMMENFUEHREN, BEIDE_BEHALTEN oder AUSLASSEN.
CREATE TABLE kontoimport_dateiauswahl (
    kontoimport_id       UUID        NOT NULL REFERENCES kontoimport (id) ON DELETE CASCADE,
    kontoimport_datei_id UUID        NOT NULL REFERENCES kontoimport_datei (id) ON DELETE CASCADE,
    auswahl              VARCHAR(40) NOT NULL,
    PRIMARY KEY (kontoimport_id, kontoimport_datei_id)
);

CREATE INDEX kontoimport_dateiauswahl_datei ON kontoimport_dateiauswahl (kontoimport_datei_id);

-- Einzelne Dubletten, abweichend von ihrer Datei: die Buchung an position der Datei, wie in kontoauszug_zeile.
CREATE TABLE kontoimport_einzelauswahl (
    kontoimport_id       UUID        NOT NULL REFERENCES kontoimport (id) ON DELETE CASCADE,
    kontoimport_datei_id UUID        NOT NULL REFERENCES kontoimport_datei (id) ON DELETE CASCADE,
    position             INTEGER     NOT NULL,
    auswahl              VARCHAR(40) NOT NULL,
    PRIMARY KEY (kontoimport_id, kontoimport_datei_id, position),
    CONSTRAINT kontoimport_einzelauswahl_position_nicht_negativ CHECK (position >= 0)
);

CREATE INDEX kontoimport_einzelauswahl_datei ON kontoimport_einzelauswahl (kontoimport_datei_id);

-- Buchungen von Hand, die in den Auszügen fehlen: BEHALTEN oder LOESCHEN. Ohne Fremdschlüssel auf buchung, damit
-- sich eine Buchung weiter löschen lässt; eine gelöschte zählt in der Vorschau nicht mehr.
CREATE TABLE kontoimport_nicht_gefunden (
    kontoimport_id UUID        NOT NULL REFERENCES kontoimport (id) ON DELETE CASCADE,
    buchung_id     UUID        NOT NULL,
    auswahl        VARCHAR(40) NOT NULL,
    PRIMARY KEY (kontoimport_id, buchung_id)
);
