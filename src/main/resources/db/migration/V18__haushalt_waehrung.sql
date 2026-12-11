-- Währung des Haushalts (#221, ADR 0030): Vorbelegung neuer Fachobjekte und Zielwährung der Summen über sie. Bestehende
-- Haushalte bekommen EUR, die bisher einzige erlaubte Währung; neue setzt die Anwendung (kein Default). Enum wie alle
-- als VARCHAR(40) ohne CHECK.
ALTER TABLE haushalt
    ADD COLUMN waehrung VARCHAR(40) NOT NULL DEFAULT 'EUR';

ALTER TABLE haushalt
    ALTER COLUMN waehrung DROP DEFAULT;
