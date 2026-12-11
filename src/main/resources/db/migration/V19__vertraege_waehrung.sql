-- Währung je Vertrag statt je Betrag (#221, ADR 0030): Die Beträge eines Vertrags speichern nur noch ihren Wert, die
-- Währung steht einmal am Vertrag. Bisher war nur EUR erlaubt (ErlaubteWaehrung), und alle Beträge eines Vertrags
-- hatten dieselbe (GleicheWaehrung); die Migration übernimmt daher EUR und bricht ab, falls es doch eine andere gibt.
-- Per DEFAULT statt UPDATE: Ein UPDATE prüfte die Zeilen gegen die Regeln aus V16, Altdaten mit Verstößen hielten die
-- Migration sonst auf.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM vertrag_preis WHERE betrag_waehrung <> 'EUR')
        OR EXISTS (SELECT 1 FROM vertrag_einmalkosten WHERE betrag_waehrung <> 'EUR')
        OR EXISTS (SELECT 1 FROM vertrag WHERE preissteigerung_betrag_waehrung <> 'EUR') THEN
        RAISE EXCEPTION 'vertrag: Betrag in einer anderen Währung als EUR, bitte vor der Migration von Hand bereinigen';
    END IF;
END $$;

ALTER TABLE vertrag
    ADD COLUMN waehrung VARCHAR(40) NOT NULL DEFAULT 'EUR',
    DROP CONSTRAINT vertrag_preissteigerung_betrag_mit_waehrung,
    DROP COLUMN preissteigerung_betrag_waehrung;

ALTER TABLE vertrag
    ALTER COLUMN waehrung DROP DEFAULT;

ALTER TABLE vertrag
    RENAME COLUMN preissteigerung_betrag_wert TO preissteigerung_betrag;

ALTER TABLE vertrag_preis
    DROP COLUMN betrag_waehrung;

ALTER TABLE vertrag_preis
    RENAME COLUMN betrag_wert TO betrag;

ALTER TABLE vertrag_einmalkosten
    DROP COLUMN betrag_waehrung;

ALTER TABLE vertrag_einmalkosten
    RENAME COLUMN betrag_wert TO betrag;
