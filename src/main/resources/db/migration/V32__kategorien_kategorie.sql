-- Kategorienkatalog je Haushalt (#414, ADR 0057): Verträge und später Buchungen nutzen denselben Katalog. Jeder
-- Haushalt bekommt Kopien der Standardkategorien mit eigenen IDs; vertrag.kategorie_id zeigt danach auf die Kopie im
-- eigenen Haushalt, ohne Fremdschlüssel über die Modulgrenze (ADR 0005). vertrag_kategorie entfällt.

-- Eigene Kategorien konnte bisher kein Endpunkt anlegen. Gibt es doch welche, lieber abbrechen als sie still
-- übernehmen oder verlieren.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM vertrag_kategorie WHERE haushalt_id IS NOT NULL) THEN
        RAISE EXCEPTION 'vertrag_kategorie: eigene Kategorien eines Haushalts, bitte vor der Migration von Hand bereinigen';
    END IF;
END $$;

CREATE TABLE kategorie (
    id               UUID PRIMARY KEY,
    haushalt_id      UUID         NOT NULL,
    version          BIGINT       NOT NULL,
    angelegt_am      TIMESTAMPTZ  NOT NULL,
    angelegt_von     UUID,
    geaendert_am     TIMESTAMPTZ  NOT NULL,
    geaendert_von    UUID,
    schluessel       VARCHAR(40),
    name             VARCHAR(100),
    art              VARCHAR(40)  NOT NULL,
    fuer_buchungen   BOOLEAN      NOT NULL,
    fuer_vertraege   BOOLEAN      NOT NULL,
    farbe            VARCHAR(40)  NOT NULL,
    ausgeblendet     BOOLEAN      NOT NULL,
    -- Vorbereitet für Unterkategorien, noch ungenutzt.
    oberkategorie_id UUID REFERENCES kategorie (id),
    CONSTRAINT kategorie_schluessel_oder_name CHECK ((schluessel IS NULL) <> (name IS NULL)),
    CONSTRAINT kategorie_name_nicht_leer CHECK (btrim(name) <> ''),
    CONSTRAINT kategorie_mindestens_eine_verwendung CHECK (fuer_buchungen OR fuer_vertraege),
    CONSTRAINT kategorie_vertraege_nur_ausgabe CHECK (NOT fuer_vertraege OR art = 'AUSGABE')
);

-- Beide beginnen mit haushalt_id und dienen auch als Index für die Trennung der Haushalte.
CREATE UNIQUE INDEX kategorie_schluessel_eindeutig ON kategorie (haushalt_id, schluessel);
CREATE UNIQUE INDEX kategorie_name_eindeutig ON kategorie (haushalt_id, lower(name));

-- Die Standardkategorien wie in KategorieSchluessel. Auch Haushalte, die nur in vertrag vorkommen, bekommen sie, damit
-- jeder Vertrag eine Kategorie im eigenen Haushalt findet.
INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, schluessel, art, fuer_buchungen,
    fuer_vertraege, farbe, ausgeblendet)
SELECT gen_random_uuid(), h.haushalt_id, 0, now(), now(), s.schluessel, s.art, s.fuer_buchungen, s.fuer_vertraege,
    s.farbe, false
FROM (SELECT id AS haushalt_id FROM haushalt UNION SELECT haushalt_id FROM vertrag) h
CROSS JOIN (VALUES
    ('STREAMING_ABOS', 'AUSGABE', true, true, 'VIOLETT'),
    ('SOFTWARE_APPS', 'AUSGABE', true, true, 'BLAU'),
    ('VERSICHERUNG', 'AUSGABE', true, true, 'TUERKIS'),
    ('MOBILFUNK_INTERNET', 'AUSGABE', true, true, 'ORANGE'),
    ('MITGLIEDSCHAFTEN', 'AUSGABE', true, true, 'PINK'),
    ('GEBUEHREN_BEITRAEGE', 'AUSGABE', true, true, 'GELB'),
    ('SONSTIGES', 'AUSGABE', true, true, 'GRAU'),
    ('LEBENSMITTEL', 'AUSGABE', true, false, 'GRUEN'),
    ('WOHNEN', 'AUSGABE', true, true, 'BLAU'),
    ('MOBILITAET', 'AUSGABE', true, true, 'ORANGE'),
    ('GESUNDHEIT', 'AUSGABE', true, true, 'PINK'),
    ('FREIZEIT', 'AUSGABE', true, true, 'VIOLETT'),
    ('KLEIDUNG', 'AUSGABE', true, false, 'GELB'),
    ('GEHALT', 'EINNAHME', true, false, 'GRUEN'),
    ('UMBUCHUNG', 'UMBUCHUNG', true, false, 'GRAU')
) AS s (schluessel, art, fuer_buchungen, fuer_vertraege, farbe);

-- Jeder Vertrag auf die Kopie seiner Standardkategorie im eigenen Haushalt.
ALTER TABLE vertrag DROP CONSTRAINT vertrag_kategorie_id_fkey;

UPDATE vertrag v
SET kategorie_id = k.id
FROM vertrag_kategorie alt, kategorie k
WHERE alt.id = v.kategorie_id
  AND k.haushalt_id = v.haushalt_id
  AND k.schluessel = alt.schluessel;

DROP TABLE vertrag_kategorie;
