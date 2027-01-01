-- Standardfarben wie im Canvas (#427): V32 hatte sechs Standardkategorien andere Farben gegeben, sodass sich Wohnen und
-- Software & Apps Blau und Mobilität und Mobilfunk & Internet Orange teilten. Umgefärbt wird nur, wo noch die Farbe
-- aus V32 steht; eine selbst gewählte Farbe bleibt. Neue Haushalte bekommen die Farben aus KategorieSchluessel.
UPDATE kategorie k
SET farbe = f.neu, version = k.version + 1, geaendert_am = now()
FROM (VALUES
    ('MOBILFUNK_INTERNET', 'ORANGE', 'PINK'),
    ('MITGLIEDSCHAFTEN', 'PINK', 'ORANGE'),
    ('WOHNEN', 'BLAU', 'BRAUN'),
    ('MOBILITAET', 'ORANGE', 'INDIGO'),
    ('FREIZEIT', 'VIOLETT', 'PFLAUME'),
    ('KLEIDUNG', 'GELB', 'OLIV')
) AS f (schluessel, alt, neu)
WHERE k.schluessel = f.schluessel AND k.farbe = f.alt;
