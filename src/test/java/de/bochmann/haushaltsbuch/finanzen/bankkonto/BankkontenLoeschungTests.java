package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Bankkonten eines gelöschten Haushalts löschen, auch private aller Mitglieder. */
@FachmodulTest
class BankkontenLoeschungTests {

	@Autowired
	private BankkontoService service;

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
		bankkonto(haushalt, UUID.randomUUID(), 1L);
		bankkonto(haushalt, UUID.randomUUID(), 2L);
		UUID fremdes = bankkonto(anderer, UUID.randomUUID(), 1L);

		// Wie im Request: Die Session gilt schon für den Haushalt, das Ereignis kommt in ihrer Transaktion.
		HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status -> {
			ereignisse.publishEvent(new HaushaltGeloescht(haushalt));
			return null;
		}));

		assertThat(anzahl("haushalt_id = ?", haushalt)).isZero();
		assertThat(anzahl("id = ?", fremdes)).isOne();
	}

	private UUID bankkonto(UUID haushaltId, UUID nutzerId, long kontonummer) {
		var anfrage = new BankkontoAnfrage("ING", null, "Konto", Kontotyp.GIROKONTO, "EUR",
				Testibans.deutsch(Testibans.ING, kontonummer), null);
		return HaushaltKontext.fuer(haushaltId, () -> service.anlegen(anfrage, nutzerId)).id();
	}

	private int anzahl(String bedingung, UUID wert) {
		return jdbc.sql("SELECT count(*) FROM bankkonto WHERE " + bedingung).param(wert).query(Integer.class).single();
	}

}
