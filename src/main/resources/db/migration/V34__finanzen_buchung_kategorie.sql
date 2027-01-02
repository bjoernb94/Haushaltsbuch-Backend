-- Kategorie an der Buchung (#417, ADR 0058): nur die ID aus dem Katalog des Haushalts (Modul kategorien), ohne
-- Fremdschlüssel über die Modulgrenze (ADR 0005), dazu woher sie kommt. Ohne Kategorie ist die Buchung offen und hat
-- keine Herkunft.
ALTER TABLE buchung ADD COLUMN kategorie_id UUID;
ALTER TABLE buchung ADD COLUMN kategorie_herkunft VARCHAR(40);

ALTER TABLE buchung ADD CONSTRAINT buchung_kategorie_mit_herkunft
    CHECK ((kategorie_id IS NULL) = (kategorie_herkunft IS NULL));

-- Für die Nutzung je Kategorie und das Umstellen beim Löschen einer Kategorie.
CREATE INDEX buchung_kategorie_idx ON buchung (kategorie_id);
