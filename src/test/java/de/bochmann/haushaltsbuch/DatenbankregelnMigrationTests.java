package de.bochmann.haushaltsbuch;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Migrationen V15 und V16 (#192): Die Datenbank lehnt als letzte Absicherung ab, was gegen eine einfache Regel
 * verstößt (ADR 0024). Bestehende Zeilen prüft sie nicht ({@code NOT VALID}), erst, wenn sie geändert werden. Ohne
 * Spring: eine eigene Datenbank im gemeinsamen Container, Flyway bis V14, Altdaten per SQL, dann der Rest. Die
 * Prüfungen laufen gegen das neueste Schema (seit V19 Beträge ohne Währung).
 */
class DatenbankregelnMigrationTests {

	private static final UUID SONSTIGES = UUID.fromString("df419f96-28b5-4851-88c2-4634032072e6");

	private static final UUID ALT_UNGUELTIG = UUID.randomUUID();

	private static JdbcTemplate jdbc;

	@BeforeAll
	static void migrieren() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("datenbankregeln");
		migrieren(datenbank, "14");
		jdbc = new JdbcTemplate(datenbank);
		vertragV14(ALT_UNGUELTIG);
		jdbc.update("UPDATE vertrag SET anbieter = ' ', kuendigungsfrist_monate = -1 WHERE id = ?", ALT_UNGUELTIG);
		jdbc.update("INSERT INTO vertrag_unterbrechung (id, vertrag_id, von, bis, art)"
				+ " VALUES (gen_random_uuid(), ?, '2025-06-01', '2025-05-01', 'KUENDIGUNG')", ALT_UNGUELTIG);
		migrieren(datenbank, "latest");
	}

	@Test
	void bestehendeVerstoesseHaltenDieMigrationNichtAuf() {
		assertThat(jdbc.queryForObject("SELECT anbieter FROM vertrag WHERE id = ?", String.class, ALT_UNGUELTIG))
				.isEqualTo(" ");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM vertrag_unterbrechung WHERE vertrag_id = ?", Long.class,
				ALT_UNGUELTIG)).isOne();
	}

	/** Wie beim nächsten Speichern durch die Anwendung: Die geänderte Zeile muss alle Regeln erfüllen. */
	@Test
	void bestehenderVerstossFaelltBeimAendernAuf() {
		assertThatThrownBy(() -> jdbc.update("UPDATE vertrag SET notiz = 'neu' WHERE id = ?", ALT_UNGUELTIG))
				.isInstanceOf(DataIntegrityViolationException.class)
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
			vertrag_kategorie_name_nicht_leer           | INSERT INTO vertrag_kategorie (id, haushalt_id, name, reihenfolge) VALUES (?, gen_random_uuid(), '', 10)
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

	private static void migrieren(DataSource datenbank, String bis) {
		Flyway.configure().dataSource(datenbank).locations("classpath:db/migration").target(bis).load().migrate();
	}

	/** Gültig, kündbar, ohne optionale Angaben, mit einem Preis ab Beginn; im neuesten Schema. */
	private static void vertrag(UUID id) {
		jdbc.update("""
				INSERT INTO vertrag (id, haushalt_id, version, angelegt_am, geaendert_am, anbieter, kategorie_id,
				    waehrung, zahlweise, kuendbar, beginn, erinnerung_sonderkuendigung)
				VALUES (?, gen_random_uuid(), 0, now(), now(), 'Anbieter', ?, 'EUR', 'MONATLICH', true, '2025-01-01',
				    true)""", id, SONSTIGES);
		jdbc.update("INSERT INTO vertrag_preis (vertrag_id, gueltig_ab, betrag) VALUES (?, '2025-01-01', 9.99)", id);
	}

	/** Wie {@link #vertrag}, im Schema von V14 (Altdaten vor den Prüfungen). */
	private static void vertragV14(UUID id) {
		jdbc.update("""
						INSERT INTO vertrag (id, haushalt_id, version, angelegt_am, geaendert_am, anbieter, kategorie_id,
						    zahlweise, kuendbar, beginn, erinnerung_sonderkuendigung)
						VALUES (?, gen_random_uuid(), 0, now(), now(), 'Anbieter', ?, 'MONATLICH', true, '2025-01-01', true)""",
				id, SONSTIGES);
		jdbc.update("INSERT INTO vertrag_preis (vertrag_id, gueltig_ab, betrag_wert, betrag_waehrung)"
				+ " VALUES (?, '2025-01-01', 9.99, 'EUR')", id);
	}

}
