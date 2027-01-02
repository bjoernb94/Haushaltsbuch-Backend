package de.bochmann.haushaltsbuch;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Migrationen V15, V16 (#192), V23 (#318), V24 (#320), V27 (#324), V28 (#325), V29 (#326) und V30 (#374): Die Datenbank
 * lehnt als letzte Absicherung ab, was gegen eine einfache Regel verstößt (ADR 0024), seit V30 auch für bestehende
 * Zeilen. Ohne Spring: eine eigene Datenbank im gemeinsamen Container, mit allen Migrationen samt den Testmigrationen.
 * Die Prüfungen laufen gegen das neueste Schema (seit V19 Beträge ohne Währung).
 */
class DatenbankregelnMigrationTests {

	/** Standardkategorie {@code SONSTIGES} bis V31, als es sie einmal für alle Haushalte gab. */
	private static final UUID SONSTIGES = UUID.fromString("df419f96-28b5-4851-88c2-4634032072e6");

	private static JdbcTemplate jdbc;

	@BeforeAll
	static void migrieren() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("datenbankregeln");
		migrieren(datenbank, "latest");
		jdbc = new JdbcTemplate(datenbank);
	}

	/**
	 * Keine Regel bleibt {@code NOT VALID}, in keinem Modul: Sie gilt dann auch für die bestehenden Zeilen, und eine
	 * neue ohne {@code VALIDATE} fällt hier auf.
	 */
	@Test
	void alleRegelnGeltenFuerBestehendeZeilen() {
		assertThat(jdbc.queryForList("""
				SELECT c.conrelid::regclass || '.' || c.conname FROM pg_constraint c
				JOIN pg_namespace n ON n.oid = c.connamespace
				WHERE n.nspname = current_schema() AND NOT c.convalidated""", String.class)).isEmpty();
	}

	/** Altdaten mit einem Verstoß halten V30 auf, statt still gültig zu werden; die Meldung nennt die Regel. */
	@Test
	void bestehenderVerstossHaeltDieMigrationAuf() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("datenbankregeln_altdaten");
		migrieren(datenbank, "14");
		JdbcTemplate altdaten = new JdbcTemplate(datenbank);
		UUID id = UUID.randomUUID();
		vertragV14(altdaten, id);
		altdaten.update("UPDATE vertrag SET anbieter = ' ' WHERE id = ?", id);
		migrieren(datenbank, "29");

		assertThatThrownBy(() -> migrieren(datenbank, "latest")).isInstanceOf(FlywayException.class)
				.hasMessageContaining("vertrag_anbieter_nicht_leer");
	}

	@Test
	void gueltigeZeilenBestehen() {
		UUID prozent = UUID.randomUUID();
		vertrag(prozent);
		jdbc.update("""
				UPDATE vertrag SET bezeichnung = 'Tarif', vertragsnummer = 'K-1', notiz = 'Notiz', anteil_prozent = 100,
				    kuendigungsfrist_monate = 0, verlaengerung = 'MONATLICH', laufzeitende = beginn,
				    preissteigerung_art = 'PROZENT', preissteigerung_prozent = 100, preissteigerung_rhythmus = 'JAEHRLICH',
				    preissteigerung_naechste_am = '2027-01-01'
				WHERE id = ?""", prozent);
		UUID betrag = UUID.randomUUID();
		vertrag(betrag);
		jdbc.update("""
				UPDATE vertrag SET kuendbar = false, preissteigerung_art = 'BETRAG', preissteigerung_betrag = 0.01,
				    preissteigerung_rhythmus = 'JAEHRLICH', preissteigerung_naechste_am = '2027-01-01'
				WHERE id = ?""", betrag);
		jdbc.update("INSERT INTO vertrag_unterbrechung (id, vertrag_id, von, bis, art)"
				+ " VALUES (gen_random_uuid(), ?, '2025-06-01', '2025-06-01', 'KUENDIGUNG')", betrag);
		jdbc.update("INSERT INTO vertrag_einmalkosten (vertrag_id, bezeichnung, faellig_am, betrag)"
				+ " VALUES (?, 'Router', '2025-01-01', 0.01)", betrag);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM vertrag WHERE id IN (?, ?)", Long.class, prozent, betrag))
				.isEqualTo(2);
	}

	/** {@code ?} ist die ID eines gültigen Vertrags mit einem Preis, auch als ID neuer Zeilen. */
	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', textBlock = """
			haushalt_name_nicht_leer                    | INSERT INTO haushalt (id, name, waehrung, angelegt_am, geaendert_am) VALUES (?, '  ', 'EUR', now(), now())
			vertrag_anbieter_nicht_leer                 | UPDATE vertrag SET anbieter = '' WHERE id = ?
			vertrag_bezeichnung_nicht_leer              | UPDATE vertrag SET bezeichnung = ' ' WHERE id = ?
			vertrag_vertragsnummer_nicht_leer           | UPDATE vertrag SET vertragsnummer = '' WHERE id = ?
			vertrag_notiz_nicht_leer                    | UPDATE vertrag SET notiz = '' WHERE id = ?
			vertrag_anteil_prozent_bereich              | UPDATE vertrag SET anteil_prozent = 0 WHERE id = ?
			vertrag_anteil_prozent_bereich              | UPDATE vertrag SET anteil_prozent = 100.1 WHERE id = ?
			vertrag_kuendigungsfrist_nicht_negativ      | UPDATE vertrag SET kuendigungsfrist_monate = -1 WHERE id = ?
			vertrag_nicht_kuendbar_ohne_frist           | UPDATE vertrag SET kuendbar = false, kuendigungsfrist_monate = 1 WHERE id = ?
			vertrag_nicht_kuendbar_ohne_frist           | UPDATE vertrag SET kuendbar = false, verlaengerung = 'MONATLICH' WHERE id = ?
			vertrag_laufzeitende_nach_beginn            | UPDATE vertrag SET laufzeitende = beginn - 1 WHERE id = ?
			vertrag_preissteigerung_vollstaendig        | UPDATE vertrag SET preissteigerung_art = 'PROZENT', preissteigerung_prozent = 2 WHERE id = ?
			vertrag_preissteigerung_ein_wert            | UPDATE vertrag SET preissteigerung_prozent = 2 WHERE id = ?
			vertrag_preissteigerung_ein_wert            | UPDATE vertrag SET preissteigerung_art = 'PROZENT', preissteigerung_rhythmus = 'JAEHRLICH', preissteigerung_naechste_am = '2027-01-01' WHERE id = ?
			vertrag_preissteigerung_prozent_bereich     | UPDATE vertrag SET preissteigerung_art = 'PROZENT', preissteigerung_prozent = 0, preissteigerung_rhythmus = 'JAEHRLICH', preissteigerung_naechste_am = '2027-01-01' WHERE id = ?
			vertrag_preissteigerung_prozent_bereich     | UPDATE vertrag SET preissteigerung_art = 'PROZENT', preissteigerung_prozent = 100.01, preissteigerung_rhythmus = 'JAEHRLICH', preissteigerung_naechste_am = '2027-01-01' WHERE id = ?
			vertrag_preissteigerung_betrag_positiv      | UPDATE vertrag SET preissteigerung_art = 'BETRAG', preissteigerung_betrag = 0, preissteigerung_rhythmus = 'JAEHRLICH', preissteigerung_naechste_am = '2027-01-01' WHERE id = ?
			vertrag_preis_betrag_positiv                | UPDATE vertrag_preis SET betrag = 0 WHERE vertrag_id = ?
			vertrag_einmalkosten_bezeichnung_nicht_leer | INSERT INTO vertrag_einmalkosten (vertrag_id, bezeichnung, faellig_am, betrag) VALUES (?, '', '2025-01-01', 1)
			vertrag_einmalkosten_betrag_positiv         | INSERT INTO vertrag_einmalkosten (vertrag_id, bezeichnung, faellig_am, betrag) VALUES (?, 'Router', '2025-01-01', -1)
			vertrag_unterbrechung_bis_nicht_vor_von     | INSERT INTO vertrag_unterbrechung (id, vertrag_id, von, bis, art) VALUES (gen_random_uuid(), ?, '2025-06-01', '2025-05-31', 'KUENDIGUNG')
			""")
	void lehntVerstossAb(String regel, String sql) {
		UUID id = UUID.randomUUID();
		vertrag(id);

		assertThatThrownBy(() -> jdbc.update(sql, id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(regel);
	}

	/** {@code ?} ist die ID einer gültigen eigenen Kategorie ({@link #kategorie}). */
	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', textBlock = """
			kategorie_schluessel_oder_name       | UPDATE kategorie SET schluessel = 'SONSTIGES' WHERE id = ?
			kategorie_schluessel_oder_name       | UPDATE kategorie SET name = NULL WHERE id = ?
			kategorie_name_nicht_leer            | UPDATE kategorie SET name = ' ' WHERE id = ?
			kategorie_mindestens_eine_verwendung | UPDATE kategorie SET fuer_buchungen = false, fuer_vertraege = false WHERE id = ?
			kategorie_vertraege_nur_ausgabe      | UPDATE kategorie SET art = 'EINNAHME' WHERE id = ?
			kategorie_name_eindeutig             | INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, name, art, fuer_buchungen, fuer_vertraege, farbe, ausgeblendet) SELECT gen_random_uuid(), haushalt_id, 0, now(), now(), 'eigene', 'AUSGABE', true, false, 'GRAU', false FROM kategorie WHERE id = ?
			kategorie_schluessel_eindeutig       | INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, schluessel, art, fuer_buchungen, fuer_vertraege, farbe, ausgeblendet) SELECT k.id, haushalt_id, 0, now(), now(), 'SONSTIGES', 'AUSGABE', true, true, 'GRAU', false FROM (SELECT gen_random_uuid() AS id UNION ALL SELECT gen_random_uuid()) k, kategorie WHERE kategorie.id = ?
			""")
	void lehntVerstossInKategorieAb(String regel, String sql) {
		UUID id = UUID.randomUUID();
		kategorie(id);

		assertThatThrownBy(() -> jdbc.update(sql, id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(regel);
	}

	/** Derselbe Name und Schlüssel in einem anderen Haushalt, ein Haushalt mit allen Standardkategorien. */
	@Test
	void gueltigeKategorienBestehen() {
		UUID id = UUID.randomUUID();
		kategorie(id);
		jdbc.update("""
				INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, name, art, fuer_buchungen,
				    fuer_vertraege, farbe, ausgeblendet)
				VALUES (gen_random_uuid(), gen_random_uuid(), 0, now(), now(), 'Eigene', 'EINNAHME', true, false, 'GRAU',
				    true)""");
		UUID haushalt = jdbc.queryForObject("SELECT haushalt_id FROM kategorie WHERE id = ?", UUID.class, id);
		for (String schluessel : List.of("SONSTIGES", "GEHALT", "UMBUCHUNG")) {
			jdbc.update("""
					INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, schluessel, art,
					    fuer_buchungen, fuer_vertraege, farbe, ausgeblendet)
					VALUES (gen_random_uuid(), ?, 0, now(), now(), ?, 'UMBUCHUNG', true, false, 'GRAU', false)""",
					haushalt, schluessel);
		}

		assertThat(jdbc.queryForObject("SELECT count(*) FROM kategorie WHERE haushalt_id = ?", Long.class, haushalt))
				.isEqualTo(4);
	}

	/** {@code ?} ist die ID eines gültigen Bankkontos ({@link #bankkonto}). */
	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', textBlock = """
			bankkonto_genau_eine_bank      | UPDATE bankkonto SET bank_name = 'Sparkasse' WHERE id = ?
			bankkonto_genau_eine_bank      | UPDATE bankkonto SET bank_schluessel = NULL WHERE id = ?
			bankkonto_bank_name_nicht_leer | UPDATE bankkonto SET bank_schluessel = NULL, bank_name = ' ' WHERE id = ?
			bankkonto_name_nicht_leer      | UPDATE bankkonto SET name = '' WHERE id = ?
			bankkonto_iban_bereinigt       | UPDATE bankkonto SET iban = 'de89370400440532013000' WHERE id = ?
			bankkonto_iban_bereinigt       | UPDATE bankkonto SET iban = 'DE89 3704 0044 0532 0130 00' WHERE id = ?
			bankkonto_zinssatz_bereich     | UPDATE bankkonto SET zinssatz = -0.01 WHERE id = ?
			bankkonto_zinssatz_bereich     | UPDATE bankkonto SET zinssatz = 100.01 WHERE id = ?
			bankkonto_gemeinsam_sichtbar   | UPDATE bankkonto SET inhaber_nutzer_id = NULL WHERE id = ?
			bankkonto_iban_eindeutig       | INSERT INTO bankkonto (id, haushalt_id, bank_schluessel, name, kontotyp, waehrung, iban, inhaber_nutzer_id, sichtbar_fuer_haushalt, version, angelegt_am, geaendert_am) SELECT gen_random_uuid(), haushalt_id, 'ING', 'Zweites', 'GIROKONTO', 'EUR', iban, inhaber_nutzer_id, false, 0, now(), now() FROM bankkonto WHERE id = ?
			""")
	void lehntVerstossImBankkontoAb(String regel, String sql) {
		UUID id = UUID.randomUUID();
		bankkonto(id);

		assertThatThrownBy(() -> jdbc.update(sql, id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(regel);
	}

	/** {@code ?} ist die ID einer gültigen Buchung von Hand ({@link #buchung}). */
	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', textBlock = """
			buchung_name_nicht_leer                   | UPDATE buchung SET name = ' ' WHERE id = ?
			buchung_name_laut_bank_nicht_leer         | UPDATE buchung SET herkunft = 'IMPORT', name_laut_bank = '' WHERE id = ?
			buchung_verwendungszweck_nicht_leer       | UPDATE buchung SET verwendungszweck = ' ' WHERE id = ?
			buchung_von_hand_mit_name                 | UPDATE buchung SET name = NULL WHERE id = ?
			buchung_urspruenglich_nur_zusammengefuehrt | UPDATE buchung SET herkunft = 'IMPORT', urspruenglicher_verwendungszweck = 'alt' WHERE id = ?
			buchung_urspruenglicher_verwendungszweck_nicht_leer | UPDATE buchung SET herkunft = 'IMPORT', urspruengliches_datum = datum, urspruenglicher_name = name, urspruenglicher_verwendungszweck = ' ' WHERE id = ?
			buchung_urspruenglich_nur_import          | UPDATE buchung SET urspruengliches_datum = datum, urspruenglicher_name = name WHERE id = ?
			buchung_urspruenglicher_name_nur_zusammengefuehrt | UPDATE buchung SET herkunft = 'IMPORT', urspruengliches_datum = datum WHERE id = ?
			buchung_urspruenglicher_name_nicht_leer   | UPDATE buchung SET herkunft = 'IMPORT', urspruengliches_datum = datum, urspruenglicher_name = ' ' WHERE id = ?
			buchung_von_hand_ohne_name_laut_bank      | UPDATE buchung SET name_laut_bank = 'REWE' WHERE id = ?
			buchung_buchungstext_nicht_leer           | UPDATE buchung SET herkunft = 'IMPORT', name_laut_bank = 'REWE', buchungstext = ' ' WHERE id = ?
			buchung_mandat_nicht_leer                 | UPDATE buchung SET herkunft = 'IMPORT', name_laut_bank = 'REWE', mandat = '' WHERE id = ?
			buchung_referenz_nicht_leer               | UPDATE buchung SET herkunft = 'IMPORT', name_laut_bank = 'REWE', referenz = ' ' WHERE id = ?
			buchung_gegen_iban_nicht_leer             | UPDATE buchung SET herkunft = 'IMPORT', name_laut_bank = 'REWE', gegen_iban = '' WHERE id = ?
			buchung_von_hand_ohne_bankangaben         | UPDATE buchung SET mandat = 'M-1' WHERE id = ?
			buchung_von_hand_betrag_nicht_null        | UPDATE buchung SET betrag = 0 WHERE id = ?
			buchung_kategorie_mit_herkunft            | UPDATE buchung SET kategorie_id = gen_random_uuid() WHERE id = ?
			buchung_kategorie_mit_herkunft            | UPDATE buchung SET kategorie_herkunft = 'VON_HAND' WHERE id = ?
			bankkonto_saldo_einer_ohne_auszug_je_konto | INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, datum, betrag, quelle, version, angelegt_am, geaendert_am) SELECT gen_random_uuid(), haushalt_id, bankkonto_id, datum, 1, 'EINGABE', 0, now(), now() FROM buchung WHERE id = ?
			buchung_bankkonto_id_fkey                 | UPDATE buchung SET bankkonto_id = gen_random_uuid() WHERE id = ?
			buchung_sammelzuordnung_eine_je_konto     | INSERT INTO buchung_sammelzuordnung (id, haushalt_id, bankkonto_id, version, angelegt_am, geaendert_am) SELECT gen_random_uuid(), haushalt_id, bankkonto_id, 0, now(), now() FROM buchung, generate_series(1, 2) WHERE id = ?
			buchung_sammelzuordnung_vorher_kategorie_mit_herkunft | WITH b AS (SELECT * FROM buchung WHERE id = ?), z AS (INSERT INTO buchung_sammelzuordnung (id, haushalt_id, bankkonto_id, version, angelegt_am, geaendert_am) SELECT gen_random_uuid(), haushalt_id, bankkonto_id, 0, now(), now() FROM b RETURNING id) INSERT INTO buchung_sammelzuordnung_vorher (buchung_sammelzuordnung_id, buchung_id, kategorie_herkunft) SELECT z.id, b.id, 'VON_HAND' FROM z, b
			""")
	void lehntVerstossInBuchungAb(String regel, String sql) {
		UUID id = UUID.randomUUID();
		buchung(id);

		assertThatThrownBy(() -> jdbc.update(sql, id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(regel);
	}

	/** {@code ?} ist die ID einer gelesenen Datei eines Imports ({@link #kontoimportDatei}). */
	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', textBlock = """
			kontoimport_einzelauswahl_position_nicht_negativ | INSERT INTO kontoimport_einzelauswahl (kontoimport_id, kontoimport_datei_id, position, auswahl) SELECT kontoimport_id, id, -1, 'ZUSAMMENFUEHREN' FROM kontoimport_datei WHERE id = ?
			kontoimport_uebernommen_am_nur_uebernommen | UPDATE kontoimport SET zustand = 'UEBERNOMMEN' WHERE id = (SELECT kontoimport_id FROM kontoimport_datei WHERE id = ?)
			""")
	void lehntVerstossImKontoimportAb(String regel, String sql) {
		UUID id = UUID.randomUUID();
		kontoimportDatei(id);

		assertThatThrownBy(() -> jdbc.update(sql, id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(regel);
	}

	/** {@code ?} ist die ID eines Auszugs mit Endsaldo ({@link #kontoauszug}). */
	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', textBlock = """
			bankkonto_saldo_art_mit_auszug          | INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, kontoauszug_id, art, datum, betrag, quelle, version, angelegt_am, geaendert_am) SELECT gen_random_uuid(), haushalt_id, bankkonto_id, kontoauszug_id, NULL, datum, 1, 'AUSZUG', 0, now(), now() FROM bankkonto_saldo WHERE kontoauszug_id = ?
			bankkonto_saldo_auszug_mit_auszug       | UPDATE bankkonto_saldo SET kontoauszug_id = NULL, art = NULL WHERE kontoauszug_id = ?
			bankkonto_saldo_eingabe_nur_endsaldo    | UPDATE bankkonto_saldo SET art = 'ANFANGSSALDO', quelle = 'EINGABE' WHERE kontoauszug_id = ?
			bankkonto_saldo_einer_je_auszug_und_art | INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, kontoauszug_id, art, datum, betrag, quelle, version, angelegt_am, geaendert_am) SELECT gen_random_uuid(), haushalt_id, bankkonto_id, kontoauszug_id, art, datum, 2, 'EINGABE', 0, now(), now() FROM bankkonto_saldo WHERE kontoauszug_id = ?
			kontoauszug_zeile_buchungstext_nicht_leer | INSERT INTO kontoauszug_zeile (kontoauszug_id, position, datum, betrag, buchungstext) VALUES (?, 0, '2026-11-02', 1, ' ')
			kontoauszug_zeile_mandat_nicht_leer     | INSERT INTO kontoauszug_zeile (kontoauszug_id, position, datum, betrag, mandat) VALUES (?, 0, '2026-11-02', 1, '')
			kontoauszug_zeile_referenz_nicht_leer   | INSERT INTO kontoauszug_zeile (kontoauszug_id, position, datum, betrag, referenz) VALUES (?, 0, '2026-11-02', 1, ' ')
			kontoauszug_zeile_gegen_iban_nicht_leer | INSERT INTO kontoauszug_zeile (kontoauszug_id, position, datum, betrag, gegen_iban) VALUES (?, 0, '2026-11-02', 1, '')
			buchung_kontoauszug_kontoauszug_id_fkey | INSERT INTO buchung_kontoauszug (buchung_id, kontoauszug_id) SELECT b.id, gen_random_uuid() FROM buchung b JOIN bankkonto_saldo s ON s.bankkonto_id = b.bankkonto_id WHERE s.kontoauszug_id = ?
			""")
	void lehntVerstossImSaldoAb(String regel, String sql) {
		UUID id = UUID.randomUUID();
		kontoauszug(id);

		assertThatThrownBy(() -> jdbc.update(sql, id))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(regel);
	}

	/**
	 * Saldo und Zuordnung gehören zum Auszug: Mit ihm gehen sie, die Buchung bleibt. Eine zusammengeführte Buchung
	 * von Hand ist danach eine aus dem Import mit ihren ursprünglichen Angaben, auch ohne Namen laut Bank.
	 */
	@Test
	void saldoUndZuordnungGehenMitDemAuszug() {
		UUID auszug = UUID.randomUUID();
		UUID buchung = kontoauszug(auszug);
		jdbc.update("UPDATE buchung SET herkunft = 'IMPORT', urspruengliches_datum = datum, urspruenglicher_name = name,"
				+ " urspruenglicher_verwendungszweck = verwendungszweck, verwendungszweck = NULL WHERE id = ?", buchung);
		jdbc.update("INSERT INTO buchung_kontoauszug (buchung_id, kontoauszug_id) VALUES (?, ?)", buchung, auszug);

		jdbc.update("DELETE FROM kontoauszug WHERE id = ?", auszug);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM bankkonto_saldo WHERE kontoauszug_id = ?", Long.class,
				auszug)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM buchung_kontoauszug WHERE buchung_id = ?", Long.class,
				buchung)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM buchung WHERE id = ?", Long.class, buchung)).isOne();
	}

	/** Aus einem Auszug: ohne eigenen Namen, auch mit Betrag 0; Konto löschen nimmt Buchung und Kontostand mit. */
	@Test
	void gueltigeBuchungenBestehenUndGehenMitDemKonto() {
		UUID id = UUID.randomUUID();
		buchung(id);
		jdbc.update("UPDATE buchung SET herkunft = 'IMPORT', name = NULL, name_laut_bank = 'REWE', betrag = 0,"
				+ " buchungstext = 'Lastschrift', mandat = 'M-1', referenz = 'R-1', gegen_iban = 'DE02500105170137075030'"
				+ " WHERE id = ?", id);
		UUID bankkonto = jdbc.queryForObject("SELECT bankkonto_id FROM buchung WHERE id = ?", UUID.class, id);

		jdbc.update("DELETE FROM bankkonto WHERE id = ?", bankkonto);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM buchung WHERE id = ?", Long.class, id)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM bankkonto_saldo WHERE bankkonto_id = ?", Long.class,
				bankkonto)).isZero();
	}

	@Test
	void gueltigesBankkontoBesteht() {
		UUID id = UUID.randomUUID();
		bankkonto(id);
		jdbc.update("UPDATE bankkonto SET bank_schluessel = NULL, bank_name = 'Sparkasse', zinssatz = 100,"
				+ " inhaber_nutzer_id = NULL, sichtbar_fuer_haushalt = true WHERE id = ?", id);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM bankkonto WHERE id = ?", Long.class, id)).isOne();
	}

	private static void migrieren(DataSource datenbank, String bis) {
		Flyway.configure().dataSource(datenbank).locations("classpath:db/migration").target(bis).load().migrate();
	}

	/**
	 * Gültig, kündbar, ohne optionale Angaben, mit einem Preis ab Beginn; im neuesten Schema. Die Kategorie ist nur eine
	 * ID, ohne Fremdschlüssel (ADR 0005).
	 */
	private static void vertrag(UUID id) {
		jdbc.update("""
				INSERT INTO vertrag (id, haushalt_id, version, angelegt_am, geaendert_am, anbieter, kategorie_id,
				    waehrung, zahlweise, kuendbar, beginn, erinnerung_sonderkuendigung)
				VALUES (?, gen_random_uuid(), 0, now(), now(), 'Anbieter', gen_random_uuid(), 'EUR', 'MONATLICH', true,
				    '2025-01-01', true)""", id);
		jdbc.update("INSERT INTO vertrag_preis (vertrag_id, gueltig_ab, betrag) VALUES (?, '2025-01-01', 9.99)", id);
	}

	/** Eigene Ausgabenkategorie „Eigene“ für Verträge, in einem neuen Haushalt. */
	private static void kategorie(UUID id) {
		jdbc.update("""
				INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, name, art, fuer_buchungen,
				    fuer_vertraege, farbe, ausgeblendet)
				VALUES (?, gen_random_uuid(), 0, now(), now(), 'Eigene', 'AUSGABE', false, true, 'OLIV', false)""", id);
	}

	/** Eigenes, privates Girokonto bei der ING mit Zinssatz 0, in einem neuen Haushalt. */
	private static void bankkonto(UUID id) {
		jdbc.update("""
				INSERT INTO bankkonto (id, haushalt_id, bank_schluessel, name, kontotyp, waehrung, iban, zinssatz,
				    inhaber_nutzer_id, sichtbar_fuer_haushalt, version, angelegt_am, geaendert_am)
				VALUES (?, gen_random_uuid(), 'ING', 'Konto', 'TAGESGELD', 'EUR', 'DE89370400440532013000', 0,
				    gen_random_uuid(), false, 0, now(), now())""", id);
	}

	/** Ausgabe von Hand mit Verwendungszweck in einem neuen Konto ({@link #bankkonto}), mit bekanntem Kontostand. */
	private static void buchung(UUID id) {
		UUID bankkonto = UUID.randomUUID();
		bankkonto(bankkonto);
		jdbc.update("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name, verwendungszweck, herkunft,
				    version, angelegt_am, geaendert_am)
				SELECT ?, haushalt_id, id, '2026-12-18', -42, 'Konzertkarten', 'Reihe 3', 'VON_HAND', 0, now(), now()
				FROM bankkonto WHERE id = ?""", id, bankkonto);
		jdbc.update("""
				INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, datum, betrag, quelle, version,
				    angelegt_am, geaendert_am)
				SELECT gen_random_uuid(), haushalt_id, id, '2026-12-17', 1250, 'EINGABE', 0, now(), now()
				FROM bankkonto WHERE id = ?""", bankkonto);
	}

	/** Eine gelesene Datei in einem Import zur Prüfung, in einem neuen Konto ({@link #bankkonto}). */
	private static void kontoimportDatei(UUID id) {
		UUID bankkonto = UUID.randomUUID();
		bankkonto(bankkonto);
		UUID kontoimport = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO kontoimport (id, haushalt_id, bankkonto_id, zustand, fehlversuche, letzte_aenderung_am, version,
				    angelegt_am, geaendert_am)
				SELECT ?, haushalt_id, id, 'PRUEFEN', 0, now(), 0, now(), now() FROM bankkonto WHERE id = ?""",
				kontoimport, bankkonto);
		jdbc.update("""
				INSERT INTO kontoimport_datei (id, haushalt_id, kontoimport_id, name, groesse, pruefsumme, format, ergebnis,
				    leseversuche, version, angelegt_am, geaendert_am)
				SELECT ?, haushalt_id, id, 'Umsatzanzeige.csv', 1, repeat('a', 64), 'CSV', 'GELESEN', 1, 0, now(), now()
				FROM kontoimport WHERE id = ?""", id, kontoimport);
	}

	/**
	 * Ein übernommener Auszug mit Endsaldo zu einer gelesenen Datei ({@link #kontoimportDatei}), im Konto eine Buchung
	 * ({@link #buchung}).
	 *
	 * @return die ID der Buchung
	 */
	private static UUID kontoauszug(UUID id) {
		UUID buchung = UUID.randomUUID();
		buchung(buchung);
		UUID datei = UUID.randomUUID();
		kontoimportDatei(datei);
		jdbc.update("UPDATE kontoimport SET bankkonto_id = (SELECT bankkonto_id FROM buchung WHERE id = ?),"
				+ " haushalt_id = (SELECT haushalt_id FROM buchung WHERE id = ?)"
				+ " WHERE id = (SELECT kontoimport_id FROM kontoimport_datei WHERE id = ?)", buchung, buchung, datei);
		jdbc.update("UPDATE kontoimport_datei SET haushalt_id = (SELECT haushalt_id FROM buchung WHERE id = ?)"
				+ " WHERE id = ?", buchung, datei);
		jdbc.update("""
				INSERT INTO kontoauszug (id, haushalt_id, kontoimport_datei_id, von, bis, version, angelegt_am,
				    geaendert_am)
				SELECT ?, haushalt_id, id, '2026-11-01', '2026-11-30', 0, now(), now() FROM kontoimport_datei
				WHERE id = ?""", id, datei);
		jdbc.update("""
				INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, kontoauszug_id, art, datum, betrag, quelle,
				    version, angelegt_am, geaendert_am)
				SELECT gen_random_uuid(), haushalt_id, bankkonto_id, ?, 'ENDSALDO', '2026-11-30', 1, 'AUSZUG', 0, now(),
				    now()
				FROM buchung WHERE id = ?""", id, buchung);
		return buchung;
	}

	/** Wie {@link #vertrag}, im Schema von V14 (Altdaten vor den Prüfungen). */
	private static void vertragV14(JdbcTemplate altdaten, UUID id) {
		altdaten.update("""
						INSERT INTO vertrag (id, haushalt_id, version, angelegt_am, geaendert_am, anbieter, kategorie_id,
						    zahlweise, kuendbar, beginn, erinnerung_sonderkuendigung)
						VALUES (?, gen_random_uuid(), 0, now(), now(), 'Anbieter', ?, 'MONATLICH', true, '2025-01-01', true)""",
				id, SONSTIGES);
		altdaten.update("INSERT INTO vertrag_preis (vertrag_id, gueltig_ab, betrag_wert, betrag_waehrung)"
				+ " VALUES (?, '2025-01-01', 9.99, 'EUR')", id);
	}

}
