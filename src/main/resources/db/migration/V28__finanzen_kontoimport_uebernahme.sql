-- Übernahme eines Kontoimports (#325, ADR 0052): Alle Salden eines Kontos stehen in einer Tabelle, die Buchungen
-- kennen ihre Auszüge, und eine zusammengeführte Buchung von Hand behält ihre ursprünglichen Angaben.

-- Aus dem bekannten Kontostand (höchstens einer je Konto) wird die Liste aller Salden eines Kontos: Anfangs- und
-- Endsaldo der übernommenen Auszüge, ein beim Import eingegebener Endsaldo und ein Kontostand vor der ersten Buchung
-- (BE-6). Bisher gibt es nur Letzteren, quelle EINGABE ohne Auszug; die Zeilen bleiben, wie sie sind.
ALTER TABLE bankkonto_kontostand RENAME TO bankkonto_saldo;
ALTER TABLE bankkonto_saldo DROP CONSTRAINT bankkonto_kontostand_einer_je_konto;
ALTER INDEX bankkonto_kontostand_pkey RENAME TO bankkonto_saldo_pkey;
ALTER TABLE bankkonto_saldo RENAME CONSTRAINT bankkonto_kontostand_bankkonto_id_fkey
    TO bankkonto_saldo_bankkonto_id_fkey;

-- Der Auszug, zu dem der Saldo gehört, und welcher es ist: ANFANGSSALDO am Tag vor von, ENDSALDO am Tag bis. Ohne
-- Auszug ein Kontostand am Ende von datum. Mit dem Auszug geht sein Saldo (Import löschen, IL-6).
ALTER TABLE bankkonto_saldo ADD COLUMN kontoauszug_id UUID REFERENCES kontoauszug (id) ON DELETE CASCADE;
ALTER TABLE bankkonto_saldo ADD COLUMN art VARCHAR(40);

ALTER TABLE bankkonto_saldo ADD CONSTRAINT bankkonto_saldo_art_mit_auszug
    CHECK ((kontoauszug_id IS NULL) = (art IS NULL)) NOT VALID;
-- Ein Saldo aus einer Datei gehört immer zu ihrem Auszug; eingegeben wird nur ein Endsaldo.
ALTER TABLE bankkonto_saldo ADD CONSTRAINT bankkonto_saldo_auszug_mit_auszug
    CHECK (quelle <> 'AUSZUG' OR kontoauszug_id IS NOT NULL) NOT VALID;
ALTER TABLE bankkonto_saldo ADD CONSTRAINT bankkonto_saldo_eingabe_nur_endsaldo
    CHECK (quelle <> 'EINGABE' OR art IS NULL OR art = 'ENDSALDO') NOT VALID;

-- Je Auszug höchstens ein Anfangs- und ein Endsaldo; je Konto höchstens ein Kontostand ohne Auszug.
CREATE UNIQUE INDEX bankkonto_saldo_einer_je_auszug_und_art ON bankkonto_saldo (haushalt_id, kontoauszug_id, art)
    WHERE kontoauszug_id IS NOT NULL;
CREATE UNIQUE INDEX bankkonto_saldo_einer_ohne_auszug_je_konto ON bankkonto_saldo (haushalt_id, bankkonto_id)
    WHERE kontoauszug_id IS NULL;
-- Beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
CREATE INDEX bankkonto_saldo_haushalt_bankkonto ON bankkonto_saldo (haushalt_id, bankkonto_id);
CREATE INDEX bankkonto_saldo_kontoauszug ON bankkonto_saldo (kontoauszug_id);

-- kontoauszug.anfangssaldo und endsaldo sind ab jetzt wie die Zeilen nur bis zur Übernahme da; danach stehen die
-- Salden hier. von und bis bekommt bei der Übernahme auch eine CSV ohne Zeitraum, aus ihren Buchungen (KS-15), weil
-- deren Zeilen gelöscht werden.

-- In welchen Auszügen eine Buchung steht, auch mehreren (Spec „Zuordnung zum Import“). Eine Buchung aus einem Auszug
-- hat mindestens einen; das prüft die Anwendung. Mit der Buchung oder dem Auszug geht die Zuordnung.
CREATE TABLE buchung_kontoauszug (
    buchung_id     UUID NOT NULL REFERENCES buchung (id) ON DELETE CASCADE,
    kontoauszug_id UUID NOT NULL REFERENCES kontoauszug (id) ON DELETE CASCADE,
    PRIMARY KEY (buchung_id, kontoauszug_id)
);

CREATE INDEX buchung_kontoauszug_kontoauszug ON buchung_kontoauszug (kontoauszug_id);

-- Eine Buchung von Hand, die beim Import mit einer Buchung aus dem Auszug zusammengeführt wurde, übernimmt Tag und Text
-- aus dem Auszug; ihre ursprünglichen Angaben bleiben (IL-4), damit das Löschen des Imports sie wiederherstellt.
-- Name und Betrag bleiben ohnehin.
ALTER TABLE buchung ADD COLUMN urspruengliches_datum DATE;
ALTER TABLE buchung ADD COLUMN urspruenglicher_verwendungszweck VARCHAR(500);
ALTER TABLE buchung ADD CONSTRAINT buchung_urspruenglich_nur_zusammengefuehrt
    CHECK (urspruengliches_datum IS NOT NULL OR urspruenglicher_verwendungszweck IS NULL) NOT VALID;
ALTER TABLE buchung ADD CONSTRAINT buchung_urspruenglicher_verwendungszweck_nicht_leer
    CHECK (btrim(urspruenglicher_verwendungszweck) <> '') NOT VALID;
ALTER TABLE buchung ADD CONSTRAINT buchung_urspruenglich_nur_import
    CHECK (herkunft = 'IMPORT' OR urspruengliches_datum IS NULL) NOT VALID;

-- Nennt die Bank keinen Namen, hat eine Buchung aus einem Auszug keinen; nur von Hand ist er Pflicht.
ALTER TABLE buchung DROP CONSTRAINT buchung_mit_name;
ALTER TABLE buchung ADD CONSTRAINT buchung_von_hand_mit_name CHECK (herkunft <> 'VON_HAND' OR name IS NOT NULL)
    NOT VALID;
