package de.bochmann.haushaltsbuch.finanzen.saldo;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Salden im Datenexport, nur aus Konten, die der Nutzer sieht. */
@FachmodulTest
class SaldoExportTests {

	@Autowired
	private SaldoExport export;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private JdbcClient jdbc;

	private final UUID haushalt = UUID.randomUUID();

	private final UUID nutzer = UUID.randomUUID();

	private long kontonummer = 1;

	@Test
	void exportiertSaldenSichtbarerKonten() {
		UUID eigenes = bankkonto(nutzer);
		UUID privatesEinesAnderen = bankkonto(UUID.randomUUID());
		saldo(eigenes, LocalDate.of(2026, 12, 17), new BigDecimal("1250.00"));
		saldo(privatesEinesAnderen, LocalDate.of(2026, 12, 17), BigDecimal.ONE);

		List<Exportdatei> dateien = HaushaltKontext.fuer(haushalt,
				() -> transaktion.execute(status -> export.dateien(haushalt, nutzer)));

		assertThat(dateien).extracting(Exportdatei::name).containsExactly("salden");
		assertThat(dateien.getFirst().csv().lines().toList())
				.containsExactly("bankkonto_id,kontoauszug_id,art,datum,betrag,waehrung,quelle",
						eigenes + ",,,2026-12-17,1250.00,EUR,EINGABE");
	}

	private UUID bankkonto(UUID inhaber) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO bankkonto (id, haushalt_id, bank_schluessel, name, kontotyp, waehrung, iban,
				    inhaber_nutzer_id, sichtbar_fuer_haushalt, version, angelegt_am, geaendert_am)
				VALUES (?, ?, 'ING', 'Konto', 'GIROKONTO', 'EUR', ?, ?, false, 0, now(), now())""")
				.params(id, haushalt, Testibans.deutsch(Testibans.ING, kontonummer++), inhaber)
				.update();
		return id;
	}

	private void saldo(UUID bankkonto, LocalDate datum, BigDecimal betrag) {
		jdbc.sql("""
				INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, datum, betrag, quelle, version,
				    angelegt_am, geaendert_am)
				VALUES (gen_random_uuid(), ?, ?, ?, ?, 'EINGABE', 0, now(), now())""")
				.params(haushalt, bankkonto, datum, betrag)
				.update();
	}

}
