package de.bochmann.haushaltsbuch;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Migrationen V18 und V19 (#221, ADR 0030): Haushalt und Vertrag bekommen eine Währung, die Beträge des Vertrags
 * behalten nur ihren Wert. Ohne Spring: eine eigene Datenbank im gemeinsamen Container, Flyway bis V17, Altdaten per
 * SQL, dann der Rest. Dass Altdaten mit Verstößen gegen die Regeln aus V16 die Migration nicht aufhalten, zeigt
 * {@link DatenbankregelnMigrationTests} (migriert sie bis zur neuesten Version).
 */
class WaehrungMigrationTests {

	private static final UUID SONSTIGES = UUID.fromString("df419f96-28b5-4851-88c2-4634032072e6");

	private static final UUID HAUSHALT = UUID.randomUUID();

	private static final UUID VERTRAG = UUID.randomUUID();

	private static JdbcTemplate jdbc;

	@BeforeAll
	static void migrieren() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("waehrung");
		migrieren(datenbank, "17");
		jdbc = new JdbcTemplate(datenbank);
		jdbc.update("INSERT INTO haushalt (id, angelegt_am, geaendert_am) VALUES (?, now(), now())", HAUSHALT);
		vertrag(jdbc, VERTRAG, "EUR");
		jdbc.update("""
				UPDATE vertrag SET preissteigerung_art = 'BETRAG', preissteigerung_betrag_wert = 1.50,
				    preissteigerung_betrag_waehrung = 'EUR', preissteigerung_rhythmus = 'JAEHRLICH',
				    preissteigerung_naechste_am = '2027-01-01'
				WHERE id = ?""", VERTRAG);
		jdbc.update("INSERT INTO vertrag_einmalkosten (vertrag_id, bezeichnung, faellig_am, betrag_wert, betrag_waehrung)"
				+ " VALUES (?, 'Router', '2025-01-01', 49.99, 'EUR')", VERTRAG);
		migrieren(datenbank, "latest");
	}

	@Test
	void bestehendeHaushalteBekommenEuro() {
		assertThat(jdbc.queryForObject("SELECT waehrung FROM haushalt WHERE id = ?", String.class, HAUSHALT))
				.isEqualTo("EUR");
		assertThat(spalte("haushalt", "waehrung")).isEqualTo("NO");
	}

	@Test
	void vertraegeBekommenDieWaehrungIhrerBetraege() {
		assertThat(jdbc.queryForObject("SELECT waehrung FROM vertrag WHERE id = ?", String.class, VERTRAG))
				.isEqualTo("EUR");
		assertThat(spalte("vertrag", "waehrung")).isEqualTo("NO");
	}

	@Test
	void betraegeBehaltenIhrenWert() {
		assertThat(jdbc.queryForObject("SELECT betrag FROM vertrag_preis WHERE vertrag_id = ?", BigDecimal.class,
				VERTRAG)).isEqualTo(new BigDecimal("9.99"));
		assertThat(jdbc.queryForObject("SELECT betrag FROM vertrag_einmalkosten WHERE vertrag_id = ?", BigDecimal.class,
				VERTRAG)).isEqualTo(new BigDecimal("49.99"));
		assertThat(jdbc.queryForObject("SELECT preissteigerung_betrag FROM vertrag WHERE id = ?", BigDecimal.class,
				VERTRAG)).isEqualTo(new BigDecimal("1.50"));
	}

	@Test
	void keineWaehrungMehrAnDenBetraegen() {
		assertThat(jdbc.queryForList("""
				SELECT table_name || '.' || column_name FROM information_schema.columns
				WHERE table_name IN ('vertrag', 'vertrag_preis', 'vertrag_einmalkosten')
				  AND (column_name LIKE '%waehrung' OR column_name LIKE '%wert')
				ORDER BY 1""", String.class)).containsExactly("vertrag.waehrung");
	}

	/** Bisher war nur EUR erlaubt; gibt es doch eine andere Währung, lieber abbrechen als still EUR annehmen. */
	@Test
	void brichtBeiAndererWaehrungAb() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("waehrung");
		migrieren(datenbank, "17");
		vertrag(new JdbcTemplate(datenbank), UUID.randomUUID(), "USD");

		assertThatThrownBy(() -> migrieren(datenbank, "latest")).isInstanceOf(FlywayException.class)
				.hasMessageContaining("anderen Währung als EUR");
	}

	private static void migrieren(DataSource datenbank, String bis) {
		Flyway.configure().dataSource(datenbank).locations("classpath:db/migration").target(bis).load().migrate();
	}

	/** Gültig, kündbar, mit einem Preis ab Beginn; im Schema von V17. */
	private static void vertrag(JdbcTemplate jdbc, UUID id, String waehrung) {
		jdbc.update("""
						INSERT INTO vertrag (id, haushalt_id, version, angelegt_am, geaendert_am, anbieter, kategorie_id,
						    zahlweise, kuendbar, beginn, erinnerung_sonderkuendigung)
						VALUES (?, gen_random_uuid(), 0, now(), now(), 'Anbieter', ?, 'MONATLICH', true, '2025-01-01', true)""",
				id, SONSTIGES);
		jdbc.update("INSERT INTO vertrag_preis (vertrag_id, gueltig_ab, betrag_wert, betrag_waehrung)"
				+ " VALUES (?, '2025-01-01', 9.99, ?)", id, waehrung);
	}

	private static String spalte(String tabelle, String spalte) {
		return jdbc.queryForObject("SELECT is_nullable FROM information_schema.columns"
				+ " WHERE table_name = ? AND column_name = ?", String.class, tabelle, spalte);
	}

}
