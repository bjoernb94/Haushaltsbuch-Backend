-- Der alte Stand beim gemeinsamen Zuordnen von Buchungen (#418, ADR 0059): je Buchung Kategorie und Herkunft vor der
-- Zuordnung, damit sich diese rückgängig machen lässt. Nur die letzte Zuordnung je Konto; jede neue ersetzt sie. Die
-- Kategorie steht wie an der Buchung nur als ID ohne Fremdschlüssel da (ADR 0005).
CREATE TABLE buchung_sammelzuordnung (
    id            UUID PRIMARY KEY,
    haushalt_id   UUID        NOT NULL,
    -- Gehört zum Konto und wird mit ihm gelöscht, auch beim Löschen des Haushalts.
    bankkonto_id  UUID        NOT NULL REFERENCES bankkonto (id) ON DELETE CASCADE,
    -- Die Kategorie, die die Zuordnung gesetzt hat; NULL, wenn sie die Buchungen offen gemacht hat.
    kategorie_id  UUID,
    version       BIGINT      NOT NULL,
    angelegt_am   TIMESTAMPTZ NOT NULL,
    angelegt_von  UUID,
    geaendert_am  TIMESTAMPTZ NOT NULL,
    geaendert_von UUID,
    -- Der Index beginnt mit haushalt_id und dient zugleich der Trennung der Haushalte.
    CONSTRAINT buchung_sammelzuordnung_eine_je_konto UNIQUE (haushalt_id, bankkonto_id)
);

-- Je Buchung der Stand davor; eine gelöschte Buchung fällt heraus.
CREATE TABLE buchung_sammelzuordnung_vorher (
    buchung_sammelzuordnung_id UUID        NOT NULL REFERENCES buchung_sammelzuordnung (id) ON DELETE CASCADE,
    buchung_id                 UUID        NOT NULL REFERENCES buchung (id) ON DELETE CASCADE,
    kategorie_id               UUID,
    kategorie_herkunft         VARCHAR(40),
    PRIMARY KEY (buchung_sammelzuordnung_id, buchung_id),
    CONSTRAINT buchung_sammelzuordnung_vorher_kategorie_mit_herkunft
        CHECK ((kategorie_id IS NULL) = (kategorie_herkunft IS NULL))
);

CREATE INDEX buchung_sammelzuordnung_vorher_buchung ON buchung_sammelzuordnung_vorher (buchung_id);
