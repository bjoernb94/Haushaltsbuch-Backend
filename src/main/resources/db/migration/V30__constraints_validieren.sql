-- Alle CHECKs gelten auch für die bestehenden Zeilen (#374): V15, V16, V28 und V29 haben sie NOT VALID angelegt, damit
-- Altdaten die Migration nicht aufhalten. Seitdem prüft die Anwendung dieselben Regeln, Verstöße sind also nicht zu
-- erwarten. Gibt es doch einen, bricht die Migration ab und nennt Regel und Tabelle ("check constraint … of relation …
-- is violated by some row"); dann die Zeile von Hand bereinigen, die Bedingung steht in docs/datenmodell.md.
-- VALIDATE sperrt nur SHARE UPDATE EXCLUSIVE, Lesen und Schreiben bleiben möglich.

ALTER TABLE haushalt VALIDATE CONSTRAINT haushalt_name_nicht_leer;

ALTER TABLE vertrag_kategorie VALIDATE CONSTRAINT vertrag_kategorie_name_nicht_leer;

ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_anbieter_nicht_leer;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_bezeichnung_nicht_leer;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_vertragsnummer_nicht_leer;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_notiz_nicht_leer;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_anteil_prozent_bereich;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_kuendigungsfrist_nicht_negativ;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_nicht_kuendbar_ohne_frist;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_laufzeitende_nach_beginn;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_preissteigerung_vollstaendig;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_preissteigerung_ein_wert;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_preissteigerung_prozent_bereich;
ALTER TABLE vertrag VALIDATE CONSTRAINT vertrag_preissteigerung_betrag_positiv;

ALTER TABLE vertrag_preis VALIDATE CONSTRAINT vertrag_preis_betrag_positiv;

ALTER TABLE vertrag_einmalkosten VALIDATE CONSTRAINT vertrag_einmalkosten_bezeichnung_nicht_leer;
ALTER TABLE vertrag_einmalkosten VALIDATE CONSTRAINT vertrag_einmalkosten_betrag_positiv;

ALTER TABLE vertrag_unterbrechung VALIDATE CONSTRAINT vertrag_unterbrechung_bis_nicht_vor_von;

ALTER TABLE bankkonto_saldo VALIDATE CONSTRAINT bankkonto_saldo_art_mit_auszug;
ALTER TABLE bankkonto_saldo VALIDATE CONSTRAINT bankkonto_saldo_auszug_mit_auszug;
ALTER TABLE bankkonto_saldo VALIDATE CONSTRAINT bankkonto_saldo_eingabe_nur_endsaldo;

ALTER TABLE buchung VALIDATE CONSTRAINT buchung_urspruenglich_nur_zusammengefuehrt;
ALTER TABLE buchung VALIDATE CONSTRAINT buchung_urspruenglicher_verwendungszweck_nicht_leer;
ALTER TABLE buchung VALIDATE CONSTRAINT buchung_urspruenglich_nur_import;
ALTER TABLE buchung VALIDATE CONSTRAINT buchung_von_hand_mit_name;
ALTER TABLE buchung VALIDATE CONSTRAINT buchung_urspruenglicher_name_nur_zusammengefuehrt;
ALTER TABLE buchung VALIDATE CONSTRAINT buchung_urspruenglicher_name_nicht_leer;

ALTER TABLE kontoimport VALIDATE CONSTRAINT kontoimport_uebernommen_am_nur_uebernommen;
