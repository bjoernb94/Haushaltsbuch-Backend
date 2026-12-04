-- Die Datenbank als letzte Absicherung der Regeln (#192, ADR 0024); geprüft wird zuerst in der Anwendung.
-- NOT VALID: Die Regel gilt für jede neue und geänderte Zeile, bestehende werden nicht geprüft (Bestandsdaten werden
-- nicht migriert, ein Verstoß fällt beim nächsten Speichern auf).
ALTER TABLE haushalt
    ADD CONSTRAINT haushalt_name_nicht_leer CHECK (btrim(name) <> '') NOT VALID;
