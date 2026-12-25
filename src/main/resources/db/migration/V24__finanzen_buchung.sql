-- Buchungen und bekannter Kontostand der Bankkonten (#320). Gespeichert ist der bekannte Kontostand mit Tag, nicht der
-- Anfangsbestand: Den berechnet die Anwendung beim Lesen, ebenso den Kontostand (ADR 0014, ADR 0045).

-- Steigt mit jeder Änderung an Buchungen, bekanntem Kontostand und Importen, ohne die version des Kontos; daran erkennt
-- die Übernahme eines Imports eine veraltete Vorschau (#325).
ALTER TABLE bankkonto ADD COLUMN buchungsstand BIGINT NOT NULL DEFAULT 0;

-- Betrag mit Vorzeichen in der Währung des Kontos, Ausgaben negativ. Eine Buchung aus einem Kontoauszug hat den Namen
-- laut Bank und nur einen eigenen, wenn der Nutzer ihn geändert hat; eine von Hand nur den eigenen.
CREATE TABLE buchung (
    id               UUID PRIMARY KEY,
    haushalt_id      UUID           NOT NULL,
    -- Die Buchungen gehören zum Konto und werden mit ihm gelöscht (KB-6), auch beim Löschen des Haushalts.
    bankkonto_id     UUID           NOT NULL REFERENCES bankkonto (id) ON DELETE CASCADE,
    datum            DATE           NOT NULL,
    betrag           NUMERIC(19, 2) NOT NULL,
    name             VARCHAR(200),
    name_laut_bank   VARCHAR(200),
    verwendungszweck VARCHAR(500),
    herkunft         VARCHAR(40)    NOT NULL,
    version          BIGINT         NOT NULL,
    angelegt_am      TIMESTAMPTZ    NOT NULL,
    angelegt_von     UUID,
    geaendert_am     TIMESTAMPTZ    NOT NULL,
    geaendert_von    UUID,
    CONSTRAINT buchung_name_nicht_leer CHECK (btrim(name) <> ''),
    CONSTRAINT buchung_name_laut_bank_nicht_leer CHECK (btrim(name_laut_bank) <> ''),
    CONSTRAINT buchung_verwendungszweck_nicht_leer CHECK (btrim(verwendungszweck) <> ''),
    CONSTRAINT buchung_mit_name CHECK (name IS NOT NULL OR name_laut_bank IS NOT NULL),
    -- Von Hand gibt es keinen Namen laut Bank und keinen Betrag 0 (BE-4: größer 0, die Richtung gibt das Vorzeichen).
    CONSTRAINT buchung_von_hand_ohne_name_laut_bank CHECK (herkunft <> 'VON_HAND' OR name_laut_bank IS NULL),
    CONSTRAINT buchung_von_hand_betrag_nicht_null CHECK (herkunft <> 'VON_HAND' OR betrag <> 0)
);

-- Beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte; Buchungen werden je Konto gelesen.
CREATE INDEX buchung_haushalt_bankkonto_datum ON buchung (haushalt_id, bankkonto_id, datum);

-- Höchstens ein bekannter Kontostand je Konto, am Ende des Tags datum: aus einem Saldo (AUSZUG) oder vom Nutzer
-- eingegeben (EINGABE).
CREATE TABLE bankkonto_kontostand (
    id            UUID PRIMARY KEY,
    haushalt_id   UUID           NOT NULL,
    bankkonto_id  UUID           NOT NULL REFERENCES bankkonto (id) ON DELETE CASCADE,
    datum         DATE           NOT NULL,
    betrag        NUMERIC(19, 2) NOT NULL,
    quelle        VARCHAR(40)    NOT NULL,
    version       BIGINT         NOT NULL,
    angelegt_am   TIMESTAMPTZ    NOT NULL,
    angelegt_von  UUID,
    geaendert_am  TIMESTAMPTZ    NOT NULL,
    geaendert_von UUID,
    -- Der Index beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
    CONSTRAINT bankkonto_kontostand_einer_je_konto UNIQUE (haushalt_id, bankkonto_id)
);
