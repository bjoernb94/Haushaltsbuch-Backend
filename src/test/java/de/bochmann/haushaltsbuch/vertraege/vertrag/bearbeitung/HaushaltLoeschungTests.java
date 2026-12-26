package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung.VertragServiceTests.VERSICHERUNG;
import static de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung.VertragServiceTests.iso;
import static org.assertj.core.api.Assertions.assertThat;

/** Daten eines gelöschten Haushalts löschen (#16), Fremdschlüssel der Kindtabellen mit Kaskade. */
@FachmodulTest
class HaushaltLoeschungTests {

	@Autowired
	private VertragService service;

	@Autowired
	private ApplicationEventPublisher ereignisse;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private JdbcClient jdbc;

	private final UUID haushalt = UUID.randomUUID();

	private final UUID anderer = UUID.randomUUID();

	@Test
	void loeschtVertraegeMitKindtabellenUndEigeneKategorien() {
		UUID eigene = kategorie(haushalt);
		UUID vertrag = vollstaendigerVertrag(haushalt, eigene);
		UUID fremderVertrag = vollstaendigerVertrag(anderer, VERSICHERUNG);
		UUID fremdeKategorie = kategorie(anderer);

		// Wie im Request: Die Session gilt schon für den Haushalt, das Ereignis kommt in ihrer Transaktion.
		HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status -> {
			ereignisse.publishEvent(new HaushaltGeloescht(haushalt));
			return null;
		}));

		assertThat(anzahl("vertrag WHERE haushalt_id = ?", haushalt)).isZero();
		assertThat(kindzeilen(vertrag)).isZero();
		assertThat(anzahl("vertrag_kategorie WHERE haushalt_id = ?", haushalt)).isZero();
		// Andere Haushalte und Standardkategorien bleiben.
		assertThat(anzahl("vertrag WHERE id = ?", fremderVertrag)).isOne();
		assertThat(kindzeilen(fremderVertrag)).isEqualTo(3);
		assertThat(anzahl("vertrag_kategorie WHERE id = ?", fremdeKategorie)).isOne();
		assertThat(anzahl("vertrag_kategorie WHERE id = ?", VERSICHERUNG)).isOne();
	}

	/** Kaskade in der Datenbank (V17): Auch SQL am Hibernate vorbei entfernt den Vertrag vollständig. */
	@Test
	void kindtabellenFolgenDemVertrag() {
		UUID vertrag = vollstaendigerVertrag(haushalt, VERSICHERUNG);

		jdbc.sql("DELETE FROM vertrag WHERE id = ?").param(vertrag).update();

		assertThat(kindzeilen(vertrag)).isZero();
	}

	/** Mit einem Preis, Einmalkosten und einer Unterbrechung, je eine Zeile in den Kindtabellen. */
	private UUID vollstaendigerVertrag(UUID haushaltId, UUID kategorieId) {
		var a = VertragServiceTests.anfrage(kategorieId);
		var anfrage = new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(),
				a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(),
				List.of(new VertragEinmalkostenAnfrage("Anschlussgebühr", "49.99", iso(LocalDate.of(2023, 1, 1)))),
				a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), a.beginn(),
				a.laufzeitende(), a.verlaengerung(), a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz());
		UUID id = HaushaltKontext.fuer(haushaltId, () -> service.anlegen(anfrage)).id();
		// Unterbrechungen entstehen nur bei der Wiederaufnahme; hier reicht die Zeile.
		jdbc.sql("""
						INSERT INTO vertrag_unterbrechung (id, vertrag_id, von, bis, art)
						VALUES (?, ?, DATE '2024-01-01', DATE '2024-02-29', 'KUENDIGUNG')""")
				.params(UUID.randomUUID(), id)
				.update();
		return id;
	}

	private int kindzeilen(UUID vertrag) {
		return anzahl("vertrag_preis WHERE vertrag_id = ?", vertrag)
				+ anzahl("vertrag_einmalkosten WHERE vertrag_id = ?", vertrag)
				+ anzahl("vertrag_unterbrechung WHERE vertrag_id = ?", vertrag);
	}

	private int anzahl(String tabelleUndBedingung, UUID wert) {
		return jdbc.sql("SELECT count(*) FROM " + tabelleUndBedingung).param(wert).query(Integer.class).single();
	}

	/** Eigene Kategorien kommen erst mit #34; bis dahin direkt in die Tabelle. */
	private UUID kategorie(UUID haushaltId) {
		UUID id = UUID.randomUUID();
		jdbc.sql("INSERT INTO vertrag_kategorie (id, haushalt_id, name, reihenfolge) VALUES (?, ?, 'Eigene', 100)")
				.params(id, haushaltId)
				.update();
		return id;
	}

}
