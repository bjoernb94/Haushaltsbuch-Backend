-- Angaben der Bank zu einer Buchung aus dem Auszug (#412): Buchungstext, Mandat, Referenz und IBAN der Gegenseite, jede
-- freiwillig. Regeln für Kategorien werten sie später aus. Sie stehen an der Buchung und an den gelesenen Zeilen eines
-- offenen Imports; Zeilen von vor dieser Migration haben keine und lassen sich trotzdem übernehmen.
ALTER TABLE buchung ADD COLUMN buchungstext VARCHAR(100);
ALTER TABLE buchung ADD COLUMN mandat VARCHAR(100);
ALTER TABLE buchung ADD COLUMN referenz VARCHAR(200);
ALTER TABLE buchung ADD COLUMN gegen_iban VARCHAR(34);

ALTER TABLE buchung ADD CONSTRAINT buchung_buchungstext_nicht_leer CHECK (btrim(buchungstext) <> '');
ALTER TABLE buchung ADD CONSTRAINT buchung_mandat_nicht_leer CHECK (btrim(mandat) <> '');
ALTER TABLE buchung ADD CONSTRAINT buchung_referenz_nicht_leer CHECK (btrim(referenz) <> '');
ALTER TABLE buchung ADD CONSTRAINT buchung_gegen_iban_nicht_leer CHECK (btrim(gegen_iban) <> '');
-- Eine Buchung von Hand hat keine Angaben der Bank, auch keine zusammengeführte nach dem Löschen ihres Imports (IL-4).
ALTER TABLE buchung ADD CONSTRAINT buchung_von_hand_ohne_bankangaben CHECK (herkunft <> 'VON_HAND'
    OR (buchungstext IS NULL AND mandat IS NULL AND referenz IS NULL AND gegen_iban IS NULL));

ALTER TABLE kontoauszug_zeile ADD COLUMN buchungstext VARCHAR(100);
ALTER TABLE kontoauszug_zeile ADD COLUMN mandat VARCHAR(100);
ALTER TABLE kontoauszug_zeile ADD COLUMN referenz VARCHAR(200);
ALTER TABLE kontoauszug_zeile ADD COLUMN gegen_iban VARCHAR(34);

ALTER TABLE kontoauszug_zeile ADD CONSTRAINT kontoauszug_zeile_buchungstext_nicht_leer
    CHECK (btrim(buchungstext) <> '');
ALTER TABLE kontoauszug_zeile ADD CONSTRAINT kontoauszug_zeile_mandat_nicht_leer CHECK (btrim(mandat) <> '');
ALTER TABLE kontoauszug_zeile ADD CONSTRAINT kontoauszug_zeile_referenz_nicht_leer CHECK (btrim(referenz) <> '');
ALTER TABLE kontoauszug_zeile ADD CONSTRAINT kontoauszug_zeile_gegen_iban_nicht_leer
    CHECK (btrim(gegen_iban) <> '');
