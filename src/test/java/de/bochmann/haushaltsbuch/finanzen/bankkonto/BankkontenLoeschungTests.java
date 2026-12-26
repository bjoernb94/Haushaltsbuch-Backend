package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bankkonten eines gelöschten Haushalts löschen, auch private aller Mitglieder, mit Buchungen und bekanntem Kontostand
 * (Kaskade in der Datenbank).
 */
@FachmodulTest
class BankkontenLoeschungTests {

	@Autowired
	private BankkontoRepository repository;

	@Autowired
	private ApplicationEventPublisher ereignisse;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private JdbcClient jdbc;

	private final UUID haushalt = UUID.randomUUID();

	private final UUID anderer = UUID.randomUUID();

	@Test
	void loeschtAlleKontenDesHaushalts() {
		UUID mitBuchung = bankkonto(haushalt, UUID.randomUUID(), 1L);
		bankkonto(haushalt, UUID.randomUUID(), 2L);
		UUID fremdes = bankkonto(anderer, UUID.randomUUID(), 1L);
		buchungUndKontostand(haushalt, mitBuchung);
		buchungUndKontostand(anderer, fremdes);

		// Wie im Request: Die Session gilt schon für den Haushalt, das Ereignis kommt in ihrer Transaktion.
		HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status -> {
			ereignisse.publishEvent(new HaushaltGeloescht(haushalt));
			return null;
		}));

		assertThat(anzahl("haushalt_id = ?", haushalt)).isZero();
		assertThat(anzahl("id = ?", fremdes)).isOne();
		for (String tabelle : new String[] {"buchung", "bankkonto_kontostand"}) {
			assertThat(anzahlIn(tabelle, haushalt)).as(tabelle).isZero();
			assertThat(anzahlIn(tabelle, anderer)).as(tabelle).isOne();
		}
	}

	private void buchungUndKontostand(UUID haushaltId, UUID bankkonto) {
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name, herkunft, version,
				    angelegt_am, geaendert_am)
				VALUES (gen_random_uuid(), ?, ?, '2026-12-18', -42, 'Konzertkarten', 'VON_HAND', 0, now(), now())""")
				.params(haushaltId, bankkonto).update();
		jdbc.sql("""
				INSERT INTO bankkonto_kontostand (id, haushalt_id, bankkonto_id, datum, betrag, quelle, version,
				    angelegt_am, geaendert_am)
				VALUES (gen_random_uuid(), ?, ?, '2026-12-17', 1250, 'EINGABE', 0, now(), now())""")
				.params(haushaltId, bankkonto).update();
	}

	private int anzahlIn(String tabelle, UUID haushaltId) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " WHERE haushalt_id = ?").param(haushaltId)
				.query(Integer.class).single();
	}

	private UUID bankkonto(UUID haushaltId, UUID nutzerId, long kontonummer) {
		var angaben = new Bankkontoangaben("ING", null, "Konto", Kontotyp.GIROKONTO, Waehrung.EUR,
				Testibans.deutsch(Testibans.ING, kontonummer), null);
		return HaushaltKontext.fuer(haushaltId, () -> transaktion.execute(status ->
				repository.save(new Bankkonto(angaben, nutzerId)))).getId();
	}

	private int anzahl(String bedingung, UUID wert) {
		return jdbc.sql("SELECT count(*) FROM bankkonto WHERE " + bedingung).param(wert).query(Integer.class).single();
	}

}
