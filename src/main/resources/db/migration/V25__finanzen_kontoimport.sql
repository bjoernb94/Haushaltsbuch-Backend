-- Kontoimporte (#322): Dateien zu einem Bankkonto hochladen und im Hintergrund lesen. Alles gehört zum Konto und wird
-- mit ihm gelöscht (KB-6), auch beim Löschen des Haushalts. Ein offener Import, der 7 Tage nicht geändert wurde, wird
-- gelöscht (KontoimportVerfall).

-- Ein Import je Upload-Vorgang. zustand: HOCHLADEN, LESEN, PRUEFEN, FEHLGESCHLAGEN, UEBERNOMMEN.
CREATE TABLE kontoimport (
    id                   UUID PRIMARY KEY,
    haushalt_id          UUID        NOT NULL,
    bankkonto_id         UUID        NOT NULL REFERENCES bankkonto (id) ON DELETE CASCADE,
    zustand              VARCHAR(40) NOT NULL,
    -- Wer das Lesen gestartet hat; der Job liest mit dessen Zugriff auf das Konto.
    gestartet_von        UUID,
    -- Gescheiterte Versuche des Jobs in Folge, nicht wegen einer Datei; danach FEHLGESCHLAGEN (ADR 0041).
    fehlversuche         INTEGER     NOT NULL,
    naechster_versuch_am TIMESTAMPTZ,
    -- Letzte Änderung durch den Nutzer oder das Ende des Lesens; ab hier zählt die Frist von 7 Tagen. Abfragen des
    -- Fortschritts zählen nicht.
    letzte_aenderung_am  TIMESTAMPTZ NOT NULL,
    version              BIGINT      NOT NULL,
    angelegt_am          TIMESTAMPTZ NOT NULL,
    angelegt_von         UUID,
    geaendert_am         TIMESTAMPTZ NOT NULL,
    geaendert_von        UUID,
    CONSTRAINT kontoimport_fehlversuche_nicht_negativ CHECK (fehlversuche >= 0)
);

-- Beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
CREATE INDEX kontoimport_haushalt_bankkonto ON kontoimport (haushalt_id, bankkonto_id);

-- Höchstens ein offener Import je Konto (LE-5); zwei gleichzeitige Anfragen ergeben so 409 statt zwei Importe.
CREATE UNIQUE INDEX kontoimport_einer_offen_je_konto ON kontoimport (haushalt_id, bankkonto_id)
    WHERE zustand <> 'UEBERNOMMEN';

-- Eine hochgeladene Datei. Name, Größe, Format und Ergebnis bleiben nach der Übernahme, der Inhalt nicht.
CREATE TABLE kontoimport_datei (
    id             UUID PRIMARY KEY,
    haushalt_id    UUID         NOT NULL,
    kontoimport_id UUID         NOT NULL REFERENCES kontoimport (id) ON DELETE CASCADE,
    name           VARCHAR(255) NOT NULL,
    groesse        BIGINT       NOT NULL,
    -- SHA-256 des Inhalts als Hex, um dieselbe Datei wiederzuerkennen.
    pruefsumme     VARCHAR(64)  NOT NULL,
    format         VARCHAR(40),
    -- Leer, solange die Datei nicht gelesen ist; sonst GELESEN oder der Grund, warum nicht.
    ergebnis       VARCHAR(40),
    -- Begonnene Leseversuche, auch abgestürzte: Nach zwei gilt die Datei als nicht lesbar.
    leseversuche   INTEGER      NOT NULL,
    version        BIGINT       NOT NULL,
    angelegt_am    TIMESTAMPTZ  NOT NULL,
    angelegt_von   UUID,
    geaendert_am   TIMESTAMPTZ  NOT NULL,
    geaendert_von  UUID,
    CONSTRAINT kontoimport_datei_name_nicht_leer CHECK (btrim(name) <> ''),
    CONSTRAINT kontoimport_datei_groesse_positiv CHECK (groesse > 0),
    CONSTRAINT kontoimport_datei_pruefsumme_hex CHECK (pruefsumme ~ '^[0-9a-f]{64}$'),
    CONSTRAINT kontoimport_datei_leseversuche_nicht_negativ CHECK (leseversuche >= 0)
);

CREATE INDEX kontoimport_datei_haushalt_kontoimport ON kontoimport_datei (haushalt_id, kontoimport_id);

-- Der Inhalt einer Datei, getrennt, damit Listen und Fortschritt ihn nicht laden. Bis zur Übernahme oder zum
-- Verwerfen, höchstens 10 MB je Datei und 100 MB je Import.
CREATE TABLE kontoimport_dateiinhalt (
    id                   UUID PRIMARY KEY,
    haushalt_id          UUID        NOT NULL,
    kontoimport_datei_id UUID        NOT NULL REFERENCES kontoimport_datei (id) ON DELETE CASCADE,
    inhalt               BYTEA       NOT NULL,
    version              BIGINT      NOT NULL,
    angelegt_am          TIMESTAMPTZ NOT NULL,
    angelegt_von         UUID,
    geaendert_am         TIMESTAMPTZ NOT NULL,
    geaendert_von        UUID,
    -- Der Index beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
    CONSTRAINT kontoimport_dateiinhalt_einer_je_datei UNIQUE (haushalt_id, kontoimport_datei_id)
);

-- Eine gelesene Datei: was sie über Konto, Zeitraum und Salden sagt. Was in der Datei nicht steht, ist leer.
CREATE TABLE kontoauszug (
    id                   UUID PRIMARY KEY,
    haushalt_id          UUID           NOT NULL,
    kontoimport_datei_id UUID           NOT NULL REFERENCES kontoimport_datei (id) ON DELETE CASCADE,
    iban                 VARCHAR(34),
    waehrung             VARCHAR(40),
    von                  DATE,
    bis                  DATE,
    anfangssaldo         NUMERIC(19, 2),
    endsaldo             NUMERIC(19, 2),
    version              BIGINT         NOT NULL,
    angelegt_am          TIMESTAMPTZ    NOT NULL,
    angelegt_von         UUID,
    geaendert_am         TIMESTAMPTZ    NOT NULL,
    geaendert_von        UUID,
    -- Der Index beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
    CONSTRAINT kontoauszug_einer_je_datei UNIQUE (haushalt_id, kontoimport_datei_id),
    CONSTRAINT kontoauszug_zeitraum_vollstaendig CHECK ((von IS NULL) = (bis IS NULL)),
    CONSTRAINT kontoauszug_zeitraum_geordnet CHECK (bis >= von)
);

-- Die gelesenen Buchungen eines Auszugs in der Reihenfolge der Bank, nur bis zur Übernahme oder zum Verwerfen.
-- Zeilen verschiedener Auszüge dürfen sich doppeln; das löst die Vorschau auf.
CREATE TABLE kontoauszug_zeile (
    kontoauszug_id   UUID           NOT NULL REFERENCES kontoauszug (id) ON DELETE CASCADE,
    position         INTEGER        NOT NULL,
    datum            DATE           NOT NULL,
    betrag           NUMERIC(19, 2) NOT NULL,
    name             VARCHAR(200),
    verwendungszweck VARCHAR(500),
    PRIMARY KEY (kontoauszug_id, position),
    CONSTRAINT kontoauszug_zeile_name_nicht_leer CHECK (btrim(name) <> ''),
    CONSTRAINT kontoauszug_zeile_verwendungszweck_nicht_leer CHECK (btrim(verwendungszweck) <> '')
);
