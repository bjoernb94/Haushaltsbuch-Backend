-- Nur in Tests: Tabellen für AggregatregelnTests, ein Aggregat mit Regeln über Felder und eine Liste.
CREATE TABLE test_regel_entity (
    id            UUID PRIMARY KEY,
    haushalt_id   UUID         NOT NULL,
    version       BIGINT       NOT NULL,
    angelegt_am   TIMESTAMPTZ  NOT NULL,
    angelegt_von  UUID,
    geaendert_am  TIMESTAMPTZ  NOT NULL,
    geaendert_von UUID,
    text          VARCHAR(100) NOT NULL,
    von           DATE         NOT NULL,
    bis           DATE         NOT NULL
);

CREATE TABLE test_regel_entity_eintrag (
    regel_entity_id UUID NOT NULL REFERENCES test_regel_entity (id),
    datum           DATE NOT NULL
);
