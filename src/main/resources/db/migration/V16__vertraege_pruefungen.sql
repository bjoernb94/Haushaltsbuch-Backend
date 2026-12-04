-- Die Datenbank als letzte Absicherung der Regeln (#192, ADR 0024); geprüft wird zuerst in der Anwendung
-- (Feldregeln der Anfragen, Vertragsregeln). Hier steht nur, was immer gilt: Texte nicht leer, feste Wertebereiche
-- ohne die fachlich gewählten Grenzen der Anwendung (z. B. Kündigungsfrist höchstens 24 Monate) und Regeln innerhalb
-- einer Zeile. Regeln über mehrere Tabellen (Preis ab Vertragsbeginn) bleiben in der Anwendung, Enums ohne CHECK.
-- NOT VALID: Die Regel gilt für jede neue und geänderte Zeile, bestehende werden nicht geprüft (Bestandsdaten werden
-- nicht migriert, ein Verstoß fällt beim nächsten Speichern auf).

ALTER TABLE vertrag_kategorie
    ADD CONSTRAINT vertrag_kategorie_name_nicht_leer CHECK (btrim(name) <> '') NOT VALID;

ALTER TABLE vertrag
    ADD CONSTRAINT vertrag_anbieter_nicht_leer CHECK (btrim(anbieter) <> '') NOT VALID,
    ADD CONSTRAINT vertrag_bezeichnung_nicht_leer CHECK (btrim(bezeichnung) <> '') NOT VALID,
    ADD CONSTRAINT vertrag_vertragsnummer_nicht_leer CHECK (btrim(vertragsnummer) <> '') NOT VALID,
    ADD CONSTRAINT vertrag_notiz_nicht_leer CHECK (btrim(notiz) <> '') NOT VALID,
    ADD CONSTRAINT vertrag_anteil_prozent_bereich CHECK (anteil_prozent > 0 AND anteil_prozent <= 100) NOT VALID,
    ADD CONSTRAINT vertrag_kuendigungsfrist_nicht_negativ CHECK (kuendigungsfrist_monate >= 0) NOT VALID,
    -- Nicht kündbar: Verlängerung und Kündigungsfrist werden nicht gespeichert.
    ADD CONSTRAINT vertrag_nicht_kuendbar_ohne_frist
        CHECK (kuendbar OR (verlaengerung IS NULL AND kuendigungsfrist_monate IS NULL)) NOT VALID,
    ADD CONSTRAINT vertrag_laufzeitende_nach_beginn CHECK (laufzeitende >= beginn) NOT VALID,
    -- Preissteigerung ganz oder gar nicht, mit genau einem Wert (welcher zur Art passt, prüft die Anwendung).
    ADD CONSTRAINT vertrag_preissteigerung_vollstaendig
        CHECK ((preissteigerung_art IS NULL) = (preissteigerung_rhythmus IS NULL)
            AND (preissteigerung_art IS NULL) = (preissteigerung_naechste_am IS NULL)) NOT VALID,
    ADD CONSTRAINT vertrag_preissteigerung_ein_wert
        CHECK (CASE WHEN preissteigerung_art IS NULL
                    THEN preissteigerung_prozent IS NULL AND preissteigerung_betrag_wert IS NULL
                    ELSE (preissteigerung_prozent IS NULL) <> (preissteigerung_betrag_wert IS NULL) END) NOT VALID,
    ADD CONSTRAINT vertrag_preissteigerung_prozent_bereich
        CHECK (preissteigerung_prozent > 0 AND preissteigerung_prozent <= 100) NOT VALID,
    ADD CONSTRAINT vertrag_preissteigerung_betrag_positiv CHECK (preissteigerung_betrag_wert > 0) NOT VALID,
    ADD CONSTRAINT vertrag_preissteigerung_betrag_mit_waehrung
        CHECK ((preissteigerung_betrag_wert IS NULL) = (preissteigerung_betrag_waehrung IS NULL)) NOT VALID;

ALTER TABLE vertrag_preis
    ADD CONSTRAINT vertrag_preis_betrag_positiv CHECK (betrag_wert > 0) NOT VALID;

ALTER TABLE vertrag_einmalkosten
    ADD CONSTRAINT vertrag_einmalkosten_bezeichnung_nicht_leer CHECK (btrim(bezeichnung) <> '') NOT VALID,
    ADD CONSTRAINT vertrag_einmalkosten_betrag_positiv CHECK (betrag_wert > 0) NOT VALID;

ALTER TABLE vertrag_unterbrechung
    ADD CONSTRAINT vertrag_unterbrechung_bis_nicht_vor_von CHECK (bis >= von) NOT VALID;
