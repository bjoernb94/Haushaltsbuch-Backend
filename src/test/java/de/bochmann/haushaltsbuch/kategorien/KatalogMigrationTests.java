package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.TestcontainersConfiguration;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Migration V32 (#414): Jeder Haushalt bekommt eine Kopie der Standardkategorien mit eigenen IDs, und jeder Vertrag hat
 * danach dieselbe Kategorie wie vorher, aus dem eigenen Katalog. V33 (#427) färbt die Standardkategorien wie im Canvas
 * um, nur wo noch die Farbe aus V32 steht. Ohne Spring: eine eigene Datenbank im gemeinsamen Container, Flyway bis V31,
 * Haushalte und Verträge per SQL, dann V32, eine selbst gewählte Farbe und V33.
 */
class KatalogMigrationTests {

	/** Die Standardkategorien bis V31 mit ihren festen IDs. */
	private static final Map<String, UUID> BISHER = Map.of(
			"STREAMING_ABOS", UUID.fromString("615b0c17-281e-457f-b7ce-1d0d8ed7c12c"),
			"VERSICHERUNG", UUID.fromString("7cb7a2b8-38a6-432d-8546-03b3d74f76ec"),
			"SONSTIGES", UUID.fromString("df419f96-28b5-4851-88c2-4634032072e6"));

	private static final UUID ERSTER = UUID.randomUUID();

	private static final UUID ZWEITER = UUID.randomUUID();

	/** Ein Haushalt ohne Verträge. */
	private static final UUID OHNE_VERTRAEGE = UUID.randomUUID();

	/** Verträge, deren Haushalt es in {@code haushalt} nicht gibt (Testdaten älterer Migrationstests). */
	private static final UUID NUR_IN_VERTRAEGEN = UUID.randomUUID();

	/** Je Vertrag sein Haushalt und der Schlüssel seiner Kategorie vor der Migration. */
	private static final Map<UUID, List<Object>> VORHER = new HashMap<>();

	private static JdbcTemplate jdbc;

	@BeforeAll
	static void migrieren() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("katalog");
		migrieren(datenbank, "31");
		jdbc = new JdbcTemplate(datenbank);
		for (UUID haushalt : List.of(ERSTER, ZWEITER, OHNE_VERTRAEGE)) {
			haushalt(jdbc, haushalt);
		}
		vertrag(ERSTER, "VERSICHERUNG");
		vertrag(ERSTER, "STREAMING_ABOS");
		vertrag(ERSTER, "VERSICHERUNG");
		vertrag(ZWEITER, "VERSICHERUNG");
		vertrag(ZWEITER, "SONSTIGES");
		vertrag(NUR_IN_VERTRAEGEN, "SONSTIGES");
		migrieren(datenbank, "32");
		jdbc.update("UPDATE kategorie SET farbe = 'GRUEN' WHERE haushalt_id = ? AND schluessel = 'WOHNEN'", ZWEITER);
		migrieren(datenbank, "33");
	}

	@Test
	void jederVertragBehaeltSeineKategorieAusDemEigenenKatalog() {
		assertThat(VORHER).hasSize(6);
		VORHER.forEach((vertrag, vorher) -> {
			var nachher = jdbc.queryForMap("""
					SELECT k.haushalt_id, k.schluessel FROM vertrag v JOIN kategorie k ON k.id = v.kategorie_id
					WHERE v.id = ?""", vertrag);
			assertThat(Arrays.asList(nachher.get("haushalt_id"), nachher.get("schluessel"))).as(vertrag.toString())
					.isEqualTo(vorher);
		});
		// Dieselbe Standardkategorie in zwei Haushalten sind zwei Kategorien.
		assertThat(jdbc.queryForObject("""
				SELECT count(DISTINCT kategorie_id) FROM vertrag v JOIN kategorie k ON k.id = v.kategorie_id
				WHERE k.schluessel = 'VERSICHERUNG'""", Long.class)).isEqualTo(2);
	}

	@Test
	void jederHaushaltHatAlleStandardkategorienMitEigenenIds() {
		for (UUID haushalt : List.of(ERSTER, ZWEITER, OHNE_VERTRAEGE, NUR_IN_VERTRAEGEN)) {
			assertThat(jdbc.queryForList("SELECT schluessel FROM kategorie WHERE haushalt_id = ?", String.class,
					haushalt)).as(haushalt.toString()).containsExactlyInAnyOrder(Arrays.stream(KategorieSchluessel.values())
					.map(Enum::name).toArray(String[]::new));
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM kategorie WHERE id IN (?, ?, ?)", Long.class,
				BISHER.values().toArray())).isZero();
	}

	/** V32 und V33 schreiben zusammen dieselben Angaben wie {@link KategorieSchluessel} für neue Haushalte. */
	@Test
	void angabenWieFuerNeueHaushalte() {
		for (KategorieSchluessel schluessel : KategorieSchluessel.values()) {
			var zeile = jdbc.queryForMap("""
					SELECT art, fuer_buchungen, fuer_vertraege, farbe, ausgeblendet, name, oberkategorie_id
					FROM kategorie WHERE haushalt_id = ? AND schluessel = ?""", ERSTER, schluessel.name());
			assertThat(zeile).as(schluessel.name()).containsEntry("art", schluessel.art().name())
					.containsEntry("fuer_buchungen", schluessel.fuerBuchungen())
					.containsEntry("fuer_vertraege", schluessel.fuerVertraege())
					.containsEntry("farbe", schluessel.farbe().name())
					.containsEntry("ausgeblendet", false)
					.containsEntry("name", null)
					.containsEntry("oberkategorie_id", null);
		}
	}

	/** V33 färbt nur um, wo noch die Farbe aus V32 steht, und zählt die Version hoch (409 für offene Formulare). */
	@Test
	void selbstGewaehlteFarbeBleibt() {
		assertThat(jdbc.queryForMap("SELECT farbe, version FROM kategorie WHERE haushalt_id = ? AND schluessel = 'WOHNEN'",
				ZWEITER)).containsEntry("farbe", "GRUEN").containsEntry("version", 0L);
		assertThat(jdbc.queryForMap("SELECT farbe, version FROM kategorie WHERE haushalt_id = ? AND schluessel = 'WOHNEN'",
				ERSTER)).containsEntry("farbe", "BRAUN").containsEntry("version", 1L);
	}

	@Test
	void alteTabelleUndFremdschluesselEntfallen() {
		assertThat(jdbc.queryForObject("SELECT to_regclass('vertrag_kategorie') IS NULL", Boolean.class)).isTrue();
		assertThat(jdbc.queryForList("""
				SELECT conname FROM pg_constraint WHERE conrelid = 'vertrag'::regclass AND contype = 'f'""",
				String.class)).isEmpty();
	}

	@Test
	void brichtBeiEigenenKategorienAb() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("katalog");
		migrieren(datenbank, "31");
		new JdbcTemplate(datenbank).update("INSERT INTO vertrag_kategorie (id, haushalt_id, name, reihenfolge)"
				+ " VALUES (gen_random_uuid(), gen_random_uuid(), 'Eigene', 100)");

		assertThatThrownBy(() -> migrieren(datenbank, "32")).isInstanceOf(FlywayException.class)
				.hasMessageContaining("eigene Kategorien eines Haushalts");
	}

	private static void migrieren(DataSource datenbank, String bis) {
		Flyway.configure().dataSource(datenbank).locations("classpath:db/migration").target(bis).load().migrate();
	}

	private static void haushalt(JdbcTemplate jdbc, UUID id) {
		jdbc.update("INSERT INTO haushalt (id, waehrung, angelegt_am, geaendert_am) VALUES (?, 'EUR', now(), now())", id);
	}

	/** Gültig, kündbar, mit einem Preis ab Beginn; im Schema von V31. */
	private static void vertrag(UUID haushalt, String schluessel) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO vertrag (id, haushalt_id, version, angelegt_am, geaendert_am, anbieter, kategorie_id,
				    waehrung, zahlweise, kuendbar, beginn, erinnerung_sonderkuendigung)
				VALUES (?, ?, 0, now(), now(), 'Anbieter', ?, 'EUR', 'MONATLICH', true, '2025-01-01', true)""",
				id, haushalt, BISHER.get(schluessel));
		jdbc.update("INSERT INTO vertrag_preis (vertrag_id, gueltig_ab, betrag) VALUES (?, '2025-01-01', 9.99)", id);
		VORHER.put(id, List.of(haushalt, schluessel));
	}

}
