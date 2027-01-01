package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionOperations;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Der Katalog eines Haushalts: anlegen, lesen, zum Zuordnen prüfen und sperren, mit dem Haushalt löschen. */
@FachmodulTest
class KategorienTests {

	@Autowired
	private Kategorien kategorien;

	@Autowired
	private ApplicationEventPublisher ereignisse;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private DataSource dataSource;

	private final UUID haushalt = UUID.randomUUID();

	private final UUID anderer = UUID.randomUUID();

	@BeforeEach
	void kataloge() {
		TestKategorien.katalogAnlegen(ereignisse, transaktion, haushalt);
		TestKategorien.katalogAnlegen(ereignisse, transaktion, anderer);
	}

	@Test
	void neuerHaushaltBekommtAlleStandardkategorienMitEigenenIds() {
		var alle = HaushaltKontext.fuer(haushalt, () -> kategorien.alle(UUID.randomUUID()));

		assertThat(alle).extracting(KategorieAntwort::schluessel).containsExactly(KategorieSchluessel.values());
		assertThat(alle).extracting(KategorieAntwort::version).containsOnly(0L);
		assertThat(alle).filteredOn(kategorie -> kategorie.schluessel() == KategorieSchluessel.GEHALT).singleElement()
				.satisfies(gehalt -> {
					assertThat(gehalt.art()).isEqualTo(Kategorieart.EINNAHME);
					assertThat(gehalt.fuerBuchungen()).isTrue();
					assertThat(gehalt.fuerVertraege()).isFalse();
					assertThat(gehalt.farbe()).isEqualTo(Kategoriefarbe.GRUEN);
					assertThat(gehalt.ausgeblendet()).isFalse();
					assertThat(gehalt.name()).isNull();
				});
		assertThat(TestKategorien.id(jdbc, haushalt, KategorieSchluessel.VERSICHERUNG))
				.isNotEqualTo(TestKategorien.id(jdbc, anderer, KategorieSchluessel.VERSICHERUNG));
		assertThat(jdbc.sql("SELECT count(*) FROM kategorie WHERE haushalt_id = ? AND angelegt_von IS NULL")
				.param(haushalt).query(Integer.class).single()).isEqualTo(15);
	}

	/** Nach Art, darin Standardkategorien nach Schlüssel, dann eigene nach Namen ohne Groß-/Kleinschreibung. */
	@Test
	void reihenfolgeDesKatalogs() {
		TestKategorien.eigene(jdbc, haushalt, "zinsen", Kategorieart.EINNAHME, true, false, false);
		TestKategorien.eigene(jdbc, haushalt, "Ärzte", Kategorieart.AUSGABE, true, true, true);
		TestKategorien.eigene(jdbc, haushalt, "Bonus", Kategorieart.EINNAHME, true, false, false);

		var namen = HaushaltKontext.fuer(haushalt, () -> kategorien.alle(UUID.randomUUID())).stream()
				.map(kategorie -> kategorie.schluessel() != null ? kategorie.schluessel().name() : kategorie.name())
				.toList();

		assertThat(namen).containsExactly("STREAMING_ABOS", "SOFTWARE_APPS", "VERSICHERUNG", "MOBILFUNK_INTERNET",
				"MITGLIEDSCHAFTEN", "GEBUEHREN_BEITRAEGE", "SONSTIGES", "LEBENSMITTEL", "WOHNEN", "MOBILITAET",
				"GESUNDHEIT", "FREIZEIT", "KLEIDUNG", "Ärzte", "GEHALT", "Bonus", "zinsen", "UMBUCHUNG");
	}

	@Test
	void angabenNurAusDemEigenenKatalog() {
		UUID eigene = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.WOHNEN);
		UUID fremde = TestKategorien.id(jdbc, anderer, KategorieSchluessel.WOHNEN);

		var angaben = HaushaltKontext.fuer(haushalt, () -> kategorien.angaben(List.of(eigene, fremde,
				UUID.randomUUID(), eigene)));

		assertThat(angaben).containsOnlyKeys(eigene);
		assertThat(angaben.get(eigene)).isEqualTo(new Kategorieangaben(eigene, KategorieSchluessel.WOHNEN, null,
				Kategorieart.AUSGABE, true, true, Kategoriefarbe.BRAUN, false));
	}

	@Test
	void fuerVertraegeOhneAusgeblendeteUndNurBuchungen() {
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt, "Alt", Kategorieart.AUSGABE, true, true, true);

		var liste = HaushaltKontext.fuer(haushalt, () -> kategorien.fuerVertraege());

		assertThat(liste).extracting(Kategorieangaben::schluessel).containsExactly(KategorieSchluessel.STREAMING_ABOS,
				KategorieSchluessel.SOFTWARE_APPS, KategorieSchluessel.VERSICHERUNG,
				KategorieSchluessel.MOBILFUNK_INTERNET, KategorieSchluessel.MITGLIEDSCHAFTEN,
				KategorieSchluessel.GEBUEHREN_BEITRAEGE, KategorieSchluessel.SONSTIGES, KategorieSchluessel.WOHNEN,
				KategorieSchluessel.MOBILITAET, KategorieSchluessel.GESUNDHEIT, KategorieSchluessel.FREIZEIT);
		assertThat(liste).extracting(Kategorieangaben::id).doesNotContain(ausgeblendet);
	}

	@Test
	void zuordnenNurFuerVertraegeUndAusgeblendeteNurWennSchonGesetzt() {
		UUID versicherung = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.VERSICHERUNG);
		UUID lebensmittel = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.LEBENSMITTEL);
		UUID fremde = TestKategorien.id(jdbc, anderer, KategorieSchluessel.VERSICHERUNG);
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt, "Alt", Kategorieart.AUSGABE, true, true, true);

		assertThat(zuordnen(versicherung, null)).isTrue();
		assertThat(zuordnen(lebensmittel, null)).isFalse();
		assertThat(zuordnen(fremde, null)).isFalse();
		assertThat(zuordnen(UUID.randomUUID(), null)).isFalse();
		assertThat(zuordnen(ausgeblendet, null)).isFalse();
		assertThat(zuordnen(ausgeblendet, versicherung)).isFalse();
		assertThat(zuordnen(ausgeblendet, ausgeblendet)).isTrue();
	}

	/** Die Sperre gilt nur in der Transaktion des Aufrufers; ohne eine gäbe es keine. */
	@Test
	void zuordnenNurInEinerTransaktion() {
		UUID versicherung = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.VERSICHERUNG);

		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> kategorien.fuerVertragZuordnen(versicherung,
				null))).isInstanceOf(IllegalTransactionStateException.class);
	}

	/**
	 * Wer zuordnet, hält die Zeile mit gemeinsamer Sperre: Eine andere Verbindung kann sie nicht zum Löschen sperren,
	 * aber selbst zuordnen.
	 */
	@Test
	void zuordnenSperrtGegenLoeschen() {
		UUID versicherung = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.VERSICHERUNG);

		HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status -> {
			assertThat(kategorien.fuerVertragZuordnen(versicherung, null)).isPresent();
			assertThatThrownBy(() -> sperrenVonAussen(versicherung, "FOR UPDATE NOWAIT"))
					.isInstanceOf(SQLException.class).hasMessageContaining("lock");
			try {
				sperrenVonAussen(versicherung, "FOR SHARE NOWAIT");
			}
			catch (SQLException e) {
				throw new AssertionError(e);
			}
			return null;
		}));
	}

	@Test
	void haushaltGeloeschtLoeschtNurDessenKatalog() {
		HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status -> {
			ereignisse.publishEvent(new HaushaltGeloescht(haushalt));
			return null;
		}));

		assertThat(anzahl(haushalt)).isZero();
		assertThat(anzahl(anderer)).isEqualTo(15);
	}

	private boolean zuordnen(UUID id, UUID bisher) {
		return HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status ->
				kategorien.fuerVertragZuordnen(id, bisher).isPresent()));
	}

	/** Auf einer eigenen Verbindung aus dem Pool, an der Transaktion des Tests vorbei. */
	private void sperrenVonAussen(UUID id, String sperre) throws SQLException {
		try (Connection verbindung = dataSource.getConnection();
				PreparedStatement abfrage = verbindung.prepareStatement(
						"SELECT id FROM kategorie WHERE id = ? " + sperre)) {
			abfrage.setObject(1, id);
			abfrage.executeQuery().close();
		}
	}

	private int anzahl(UUID haushaltId) {
		return jdbc.sql("SELECT count(*) FROM kategorie WHERE haushalt_id = ?").param(haushaltId)
				.query(Integer.class).single();
	}

}
