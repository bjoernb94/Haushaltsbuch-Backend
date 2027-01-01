package de.bochmann.haushaltsbuch;

import de.bochmann.haushaltsbuch.haushalt.HaushaltAngelegt;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategorieart;
import de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.util.UUID;

/**
 * Kategorien im Katalog eines Haushalts für Tests. Jeder Haushalt hat eigene Kopien der Standardkategorien mit eigenen
 * IDs; Tests holen sich die ID deshalb mit {@link #id}:
 * <pre>
 * var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
 * UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
 * </pre>
 * In einem {@code @FachmodulTest} gibt es das Modul {@code haushalt} nicht; den Katalog legt dort
 * {@link #katalogAnlegen} an.
 */
public final class TestKategorien {

	private TestKategorien() {
	}

	/** Die ID der Standardkategorie im Katalog des Haushalts. */
	public static UUID id(JdbcClient jdbc, UUID haushaltId, KategorieSchluessel schluessel) {
		return jdbc.sql("SELECT id FROM kategorie WHERE haushalt_id = ? AND schluessel = ?")
				.params(haushaltId, schluessel.name())
				.query(UUID.class)
				.single();
	}

	/** Der Katalog eines Haushalts, den es nur im Test gibt, wie beim Anlegen eines Haushalts ({@code HaushaltAngelegt}). */
	public static void katalogAnlegen(ApplicationEventPublisher ereignisse, TransactionOperations transaktion,
			UUID haushaltId) {
		transaktion.executeWithoutResult(status -> ereignisse.publishEvent(new HaushaltAngelegt(haushaltId)));
	}

	/**
	 * Eine eigene Kategorie; anlegen lässt sie sich erst mit #34, bis dahin direkt in die Tabelle.
	 *
	 * @return ihre ID
	 */
	public static UUID eigene(JdbcClient jdbc, UUID haushaltId, String name, Kategorieart art, boolean fuerBuchungen,
			boolean fuerVertraege, boolean ausgeblendet) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
						INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, name, art,
						    fuer_buchungen, fuer_vertraege, farbe, ausgeblendet)
						VALUES (?, ?, 0, now(), now(), ?, ?, ?, ?, ?, ?)""")
				.params(id, haushaltId, name, art.name(), fuerBuchungen, fuerVertraege, Kategoriefarbe.OLIV.name(),
						ausgeblendet)
				.update();
		return id;
	}

	/** Eine eigene Ausgabenkategorie für Buchungen und Verträge, nicht ausgeblendet. */
	public static UUID eigene(JdbcClient jdbc, UUID haushaltId, String name) {
		return eigene(jdbc, haushaltId, name, Kategorieart.AUSGABE, true, true, false);
	}

}
