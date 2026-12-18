-- Sprache und Format des Kontos (#300, ADR 0036), nur hier und nicht in Keycloak. Gespeichert wie alle Enums als Name
-- der Konstante (DE, DE_DE), nicht als Tag der API. Bestehende Konten bekommen Deutsch; neue setzt die Registrierung
-- (kein Default). Die Version schützt vor dem stillen Überschreiben, wenn beides auf zwei Geräten geändert wird.
ALTER TABLE nutzer
    ADD COLUMN version BIGINT      NOT NULL DEFAULT 0,
    ADD COLUMN sprache VARCHAR(40) NOT NULL DEFAULT 'DE',
    ADD COLUMN format  VARCHAR(40) NOT NULL DEFAULT 'DE_DE';

ALTER TABLE nutzer
    ALTER COLUMN sprache DROP DEFAULT,
    ALTER COLUMN format DROP DEFAULT;
