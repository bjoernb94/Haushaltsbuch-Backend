-- Bankkonten eines Haushalts (#318). Die Bank ist entweder eine aus dem Bankkatalog (bank_schluessel, Anzeigename aus
-- der Bibliothek) oder eine andere mit dem eingegebenen Namen (bank_name). Inhaber leer = gemeinsames Konto.
CREATE TABLE bankkonto (
    id                     UUID PRIMARY KEY,
    haushalt_id            UUID          NOT NULL,
    bank_schluessel        VARCHAR(40),
    bank_name              VARCHAR(100),
    name                   VARCHAR(100)  NOT NULL,
    kontotyp               VARCHAR(40)   NOT NULL,
    waehrung               VARCHAR(40)   NOT NULL,
    iban                   VARCHAR(34)   NOT NULL,
    zinssatz               NUMERIC(5, 2),
    inhaber_nutzer_id      UUID,
    sichtbar_fuer_haushalt BOOLEAN       NOT NULL,
    version                BIGINT        NOT NULL,
    angelegt_am            TIMESTAMPTZ   NOT NULL,
    angelegt_von           UUID,
    geaendert_am           TIMESTAMPTZ   NOT NULL,
    geaendert_von          UUID,
    -- Eine IBAN je Haushalt, sonst zählte der Gesamtsaldo dasselbe Geld doppelt (KA-10), auch bei privaten Konten.
    -- Der Index beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
    CONSTRAINT bankkonto_iban_eindeutig UNIQUE (haushalt_id, iban),
    CONSTRAINT bankkonto_genau_eine_bank CHECK ((bank_schluessel IS NULL) <> (bank_name IS NULL)),
    CONSTRAINT bankkonto_bank_name_nicht_leer CHECK (btrim(bank_name) <> ''),
    CONSTRAINT bankkonto_name_nicht_leer CHECK (btrim(name) <> ''),
    -- Gespeichert wird die bereinigte Form: ohne Leerzeichen, in Großbuchstaben.
    CONSTRAINT bankkonto_iban_bereinigt CHECK (iban ~ '^[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}$'),
    CONSTRAINT bankkonto_zinssatz_bereich CHECK (zinssatz >= 0 AND zinssatz <= 100),
    -- Ein gemeinsames Konto sehen immer alle im Haushalt (KA-8).
    CONSTRAINT bankkonto_gemeinsam_sichtbar CHECK (inhaber_nutzer_id IS NOT NULL OR sichtbar_fuer_haushalt)
);
