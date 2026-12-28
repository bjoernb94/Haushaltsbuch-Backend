-- Wann ein Import übernommen wurde (#326): das Datum in der Liste „Importe“ (IL-1) und in der Rückfrage beim Löschen.
-- letzte_aenderung_am zählt nur für den Verfall offener Importe und ändert sich nach der Übernahme nicht mehr; für die
-- schon übernommenen ist es deshalb der Zeitpunkt der Übernahme.
ALTER TABLE kontoimport ADD COLUMN uebernommen_am TIMESTAMPTZ;

UPDATE kontoimport SET uebernommen_am = letzte_aenderung_am WHERE zustand = 'UEBERNOMMEN';

ALTER TABLE kontoimport ADD CONSTRAINT kontoimport_uebernommen_am_nur_uebernommen
    CHECK ((zustand = 'UEBERNOMMEN') = (uebernommen_am IS NOT NULL)) NOT VALID;

-- Den eigenen Namen einer zusammengeführten Buchung kann der Nutzer leeren (BU-4), dann zeigt sie den Namen laut Bank.
-- Damit das Löschen des Imports sie trotzdem mit ihrem Namen von Hand wiederherstellt (IL-4), bleibt er wie Tag und
-- Verwendungszweck gespeichert. Bisher zusammengeführte haben ihn meist noch in name; hat der Nutzer ihn geleert, ist
-- er verloren, dann gilt der Name laut Bank.
ALTER TABLE buchung ADD COLUMN urspruenglicher_name VARCHAR(200);

UPDATE buchung SET urspruenglicher_name = COALESCE(name, name_laut_bank) WHERE urspruengliches_datum IS NOT NULL;

ALTER TABLE buchung ADD CONSTRAINT buchung_urspruenglicher_name_nur_zusammengefuehrt
    CHECK ((urspruengliches_datum IS NULL) = (urspruenglicher_name IS NULL)) NOT VALID;
ALTER TABLE buchung ADD CONSTRAINT buchung_urspruenglicher_name_nicht_leer
    CHECK (btrim(urspruenglicher_name) <> '') NOT VALID;
