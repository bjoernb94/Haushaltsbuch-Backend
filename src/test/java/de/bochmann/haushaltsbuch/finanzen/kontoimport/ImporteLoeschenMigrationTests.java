package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.TestcontainersConfiguration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migration V29 (#326): Ein schon übernommener Import bekommt als Zeitpunkt der Übernahme seine letzte Änderung, ein
 * offener keinen. Eine schon zusammengeführte Buchung von Hand behält ihren Namen von Hand, auch wenn der eigene
 * Name inzwischen geleert ist, dann den laut Bank. Ohne Spring: eine eigene Datenbank im gemeinsamen Container,
 * Flyway bis V28, Daten per SQL, dann V29.
 */
class ImporteLoeschenMigrationTests {

	private static final Instant UEBERNAHME = Instant.parse("2026-12-20T09:30:00Z");

	private static final UUID KONTO = UUID.randomUUID();

	private static final UUID UEBERNOMMEN = UUID.randomUUID();

	private static final UUID OFFEN = UUID.randomUUID();

	private static final UUID ZUSAMMENGEFUEHRT = UUID.randomUUID();

	private static final UUID OHNE_EIGENEN_NAMEN = UUID.randomUUID();

	private static final UUID VON_HAND = UUID.randomUUID();

	private static JdbcTemplate jdbc;

	@BeforeAll
	static void migrieren() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("importeloeschen");
		migrieren(datenbank, "28");
		jdbc = new JdbcTemplate(datenbank);
		jdbc.update("""
				INSERT INTO bankkonto (id, haushalt_id, bank_schluessel, name, kontotyp, waehrung, iban, zinssatz,
				    inhaber_nutzer_id, sichtbar_fuer_haushalt, version, angelegt_am, geaendert_am)
				VALUES (?, gen_random_uuid(), 'ING', 'Konto', 'GIROKONTO', 'EUR', 'DE89370400440532013000', 0,
				    gen_random_uuid(), false, 0, now(), now())""", KONTO);
		kontoimport(UEBERNOMMEN, "UEBERNOMMEN");
		kontoimport(OFFEN, "PRUEFEN");
		buchung(ZUSAMMENGEFUEHRT, "'IMPORT'", "'Strom'", "'Stadtwerke'", "'2026-11-03'");
		buchung(OHNE_EIGENEN_NAMEN, "'IMPORT'", "NULL", "'Stadtwerke'", "'2026-11-03'");
		buchung(VON_HAND, "'VON_HAND'", "'Kiosk'", "NULL", "NULL");
		migrieren(datenbank, "29");
	}

	@Test
	void uebernommenerImportHatSeineLetzteAenderungAlsUebernahme() {
		assertThat(uebernommenAm(UEBERNOMMEN)).isEqualTo(Timestamp.from(UEBERNAHME));
		assertThat(uebernommenAm(OFFEN)).isNull();
	}

	@Test
	void zusammengefuehrteBuchungBehaeltIhrenNamenVonHand() {
		assertThat(urspruenglicherName(ZUSAMMENGEFUEHRT)).isEqualTo("Strom");
		assertThat(urspruenglicherName(OHNE_EIGENEN_NAMEN)).isEqualTo("Stadtwerke");
		assertThat(urspruenglicherName(VON_HAND)).isNull();
	}

	private static Timestamp uebernommenAm(UUID id) {
		return jdbc.queryForObject("SELECT uebernommen_am FROM kontoimport WHERE id = ?", Timestamp.class, id);
	}

	private static String urspruenglicherName(UUID id) {
		return jdbc.queryForObject("SELECT urspruenglicher_name FROM buchung WHERE id = ?", String.class, id);
	}

	private static void kontoimport(UUID id, String zustand) {
		jdbc.update("""
				INSERT INTO kontoimport (id, haushalt_id, bankkonto_id, zustand, fehlversuche, letzte_aenderung_am, version,
				    angelegt_am, geaendert_am)
				SELECT ?, haushalt_id, id, ?, 0, ?, 0, now(), now() FROM bankkonto WHERE id = ?""",
				id, zustand, Timestamp.from(UEBERNAHME), KONTO);
	}

	/** Die Angaben als SQL; {@code urspruenglichesDatum} hat nur eine zusammengeführte. */
	private static void buchung(UUID id, String herkunft, String name, String nameLautBank,
			String urspruenglichesDatum) {
		jdbc.update("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name, name_laut_bank, herkunft,
				    urspruengliches_datum, version, angelegt_am, geaendert_am)
				SELECT ?, haushalt_id, id, '2026-11-02', -85, %s, %s, %s, %s, 0, now(), now()
				FROM bankkonto WHERE id = ?""".formatted(name, nameLautBank, herkunft, urspruenglichesDatum), id, KONTO);
	}

	private static void migrieren(DataSource datenbank, String bis) {
		Flyway.configure().dataSource(datenbank).locations("classpath:db/migration").target(bis).load().migrate();
	}

}
