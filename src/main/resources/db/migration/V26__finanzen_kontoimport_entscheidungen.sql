-- Import-Vorschau (#323): Eingaben des Nutzers zum Kontostand, damit sie beim Verlassen der Seite erhalten bleiben.
-- Leer, solange er nichts eingegeben hat; Dateien hinzufügen oder entfernen leert sie wieder.

-- kontostand_antwort: JA oder NEIN auf den Kontostand-Vergleich (KS-13).
-- kontostand_betrag: der eingegebene Kontostand, für die Kontostand-Frage (KS-3) oder nach NEIN.
ALTER TABLE kontoimport
    ADD COLUMN kontostand_antwort VARCHAR(40),
    ADD COLUMN kontostand_betrag  NUMERIC(19, 2);
