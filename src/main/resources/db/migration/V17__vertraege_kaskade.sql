-- Kindtabellen eines Aggregats verweisen mit ON DELETE CASCADE auf ihre Elterntabelle (#16, docs/entwicklung.md
-- „Regeln in der Datenbank“): Ein Vertrag lässt sich so auch per Massenlöschen oder SQL vollständig entfernen, z. B.
-- wenn ein Haushalt gelöscht wird. vertrag.kategorie_id bleibt ohne Kaskade, die Kategorie ist ein eigenes Objekt.
ALTER TABLE vertrag_preis
    DROP CONSTRAINT vertrag_preis_vertrag_id_fkey,
    ADD CONSTRAINT vertrag_preis_vertrag_id_fkey
        FOREIGN KEY (vertrag_id) REFERENCES vertrag (id) ON DELETE CASCADE;

ALTER TABLE vertrag_einmalkosten
    DROP CONSTRAINT vertrag_einmalkosten_vertrag_id_fkey,
    ADD CONSTRAINT vertrag_einmalkosten_vertrag_id_fkey
        FOREIGN KEY (vertrag_id) REFERENCES vertrag (id) ON DELETE CASCADE;

ALTER TABLE vertrag_unterbrechung
    DROP CONSTRAINT vertrag_unterbrechung_vertrag_id_fkey,
    ADD CONSTRAINT vertrag_unterbrechung_vertrag_id_fkey
        FOREIGN KEY (vertrag_id) REFERENCES vertrag (id) ON DELETE CASCADE;
