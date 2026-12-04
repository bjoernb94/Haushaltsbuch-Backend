package de.bochmann.haushaltsbuch.shared.fachdaten;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionOperations;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Aggregatregeln vor jedem Speichern ({@link FachEntity#regelverstoesse}, ADR 0024), an einem Aggregat nur für
 * diesen Test ({@link RegelTestdaten}).
 */
@IntegrationTest
class AggregatregelnTests {

	private static final LocalDate JANUAR = LocalDate.of(2026, 1, 1);

	private static final LocalDate MAERZ = LocalDate.of(2026, 3, 1);

	private static final LocalDate JUNI = LocalDate.of(2026, 6, 1);

	@Autowired
	private RegelTestdatenRepository repository;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private JdbcClient jdbcClient;

	private final UUID haushalt = UUID.randomUUID();

	@Test
	void gueltigesAggregatWirdGespeichert() {
		var gespeichert = imHaushalt(() -> repository.saveAndFlush(new RegelTestdaten("a", JANUAR, JUNI, MAERZ)));

		assertThat(imHaushalt(() -> repository.findById(gespeichert.getId()))).isPresent();
	}

	@Test
	void anlegenMeldetAlleVerstoesseUndSpeichertNichts() {
		// Schon bei save, nicht erst beim Flush.
		assertThatThrownBy(() -> imHaushalt(() -> repository.save(new RegelTestdaten("a", JUNI, MAERZ, JANUAR))))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> {
					assertThat(e.getVerstoesse()).containsExactly(
							new Verstoss("bis", "NichtVorVon", Map.of("von", JUNI)),
							new Verstoss("eintraege[0].datum", "ImZeitraum"));
					// Keine Werte in der Meldung, sie landet womöglich im Log.
					assertThat(e.getMessage()).contains("bis NichtVorVon", "eintraege[0].datum ImZeitraum")
							.doesNotContain(JUNI.toString());
				});
		assertThat(anzahlImHaushalt()).isZero();
	}

	@Test
	void aendernEinesFeldesWirdBeimFlushAbgelehnt() {
		UUID id = anlegen();

		assertThatThrownBy(() -> aendern(id, aggregat -> aggregat.bis = JANUAR.minusDays(1)))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> assertThat(e.getVerstoesse())
						.extracting(Verstoss::feld).containsExactly("bis", "eintraege[0].datum"));
		assertThat(laden(id).bis).isEqualTo(JUNI);
	}

	/** Die offene Frage aus #186: Löst der Hook auch aus, wenn sich nur die Liste ändert? */
	@Test
	void aendernNurDerListeWirdAbgelehnt() {
		UUID id = anlegen();

		assertThatThrownBy(() -> aendern(id, aggregat -> aggregat.eintraege.add(new RegelTestdaten.Eintrag(JUNI.plusDays(1)))))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> assertThat(e.getVerstoesse())
						.containsExactly(new Verstoss("eintraege[1].datum", "ImZeitraum")));
		assertThat(laden(id).eintraege).hasSize(1);
	}

	@Test
	void gueltigeAenderungNurDerListeWirdGespeichert() {
		UUID id = anlegen();

		aendern(id, aggregat -> aggregat.eintraege.add(new RegelTestdaten.Eintrag(JUNI)));

		var geaendert = laden(id);
		assertThat(geaendert.eintraege).hasSize(2);
		assertThat(geaendert.getVersion()).isEqualTo(1);
	}

	/**
	 * Ohne Flush im Service scheitert erst der Commit; Spring verpackt die Exception, die Fehlerbehandlung packt sie
	 * wieder aus (siehe {@code FehlerBehandlungTests}).
	 */
	@Test
	void ohneFlushScheitertDerCommit() {
		UUID id = anlegen();

		assertThatThrownBy(() -> imHaushalt(() -> transaktion.execute(status -> {
			repository.findById(id).orElseThrow().von = JUNI.plusDays(1);
			return null;
		}))).isInstanceOf(TransactionSystemException.class).hasRootCauseInstanceOf(UngueltigeEingabeException.class);
		assertThat(laden(id).von).isEqualTo(JANUAR);
	}

	/**
	 * Altdaten, die eine (neue) Regel verletzen, lassen sich lesen; beim nächsten Speichern fällt der Verstoß auf, auch
	 * wenn die Änderung ihn nicht verursacht hat (ADR 0024).
	 */
	@Test
	void altdatenFallenBeimNaechstenSpeichernAuf() {
		UUID id = anlegen();
		jdbcClient.sql("UPDATE test_regel_entity SET bis = ? WHERE id = ?").params(JANUAR.minusDays(1), id).update();

		assertThat(laden(id).bis).isEqualTo(JANUAR.minusDays(1));
		assertThatThrownBy(() -> aendern(id, aggregat -> aggregat.text = "neu"))
				.isInstanceOf(UngueltigeEingabeException.class);
	}

	private UUID anlegen() {
		return imHaushalt(() -> repository.saveAndFlush(new RegelTestdaten("a", JANUAR, JUNI, MAERZ))).getId();
	}

	/** Wie ein Service: laden, ändern und vor der Antwort flushen. */
	private void aendern(UUID id, Consumer<RegelTestdaten> aenderung) {
		imHaushalt(() -> transaktion.execute(status -> {
			aenderung.accept(repository.findById(id).orElseThrow());
			repository.flush();
			return null;
		}));
	}

	private RegelTestdaten laden(UUID id) {
		return imHaushalt(() -> repository.findById(id).orElseThrow());
	}

	private long anzahlImHaushalt() {
		return jdbcClient.sql("SELECT count(*) FROM test_regel_entity WHERE haushalt_id = ?").param(haushalt)
				.query(Long.class).single();
	}

	private <T> T imHaushalt(Supplier<T> arbeit) {
		return HaushaltKontext.fuer(haushalt, arbeit);
	}

}
