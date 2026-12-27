package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Buchungen und bekannte Kontostände im Datenexport, nur aus Konten, die der Nutzer sieht. */
@FachmodulTest
class BuchungExportTests {

	@Autowired
	private BuchungExport export;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final UUID haushalt = UUID.randomUUID();

	private final UUID nutzer = UUID.randomUUID();

	private long kontonummer = 1;

	@Test
	void exportiertBuchungenUndKontostaendeSichtbarerKonten() {
		UUID eigenes = bankkonto(nutzer, false);
		UUID privatesEinesAnderen = bankkonto(UUID.randomUUID(), false);
		UUID buchung = buchung(eigenes, LocalDate.of(2026, 12, 18), new BigDecimal("-42.00"), "Konzertkarten", null,
				"Reihe 3", "VON_HAND");
		buchung(eigenes, LocalDate.of(2026, 12, 19), new BigDecimal("-23.45"), null, "REWE MARKT GMBH", null,
				"IMPORT");
		buchung(privatesEinesAnderen, LocalDate.of(2026, 12, 18), BigDecimal.TEN, "Privat", null, null, "VON_HAND");
		kontostand(eigenes, LocalDate.of(2026, 12, 17), new BigDecimal("1250.00"));
		kontostand(privatesEinesAnderen, LocalDate.of(2026, 12, 17), BigDecimal.ONE);

		List<Exportdatei> dateien = dateien();

		assertThat(dateien).extracting(Exportdatei::name)
				.containsExactly("buchungen", "buchungen_kontoauszuege", "salden");
		String buchungen = dateien.get(0).csv();
		assertThat(buchungen.lines().toList()).hasSize(3);
		assertThat(buchungen.lines().skip(1).findFirst().orElseThrow()).startsWith(buchung + "," + eigenes
				+ ",2026-12-18,-42.00,EUR,Konzertkarten,,Reihe 3,VON_HAND,").endsWith(",,");
		assertThat(buchungen).contains(",2026-12-19,-23.45,EUR,,REWE MARKT GMBH,,IMPORT,").doesNotContain("Privat");
		assertThat(dateien.get(1).csv().lines().toList()).containsExactly("buchung_id,kontoauszug_id");
		assertThat(dateien.get(2).csv().lines().toList())
				.containsExactly("bankkonto_id,kontoauszug_id,art,datum,betrag,waehrung,quelle",
						eigenes + ",,,2026-12-17,1250.00,EUR,EINGABE");
	}

	/**
	 * Der Export bleibt ein Anhang (ADR 0046): Auch 20.000 Buchungen mit langen Verwendungszwecken passen gepackt
	 * unter 10 MB, die Grenze vieler Mailserver liegt höher. Gepackt wie in {@code nutzer.export.Exportarchiv}.
	 */
	@Test
	void zwanzigtausendBuchungenBleibenUnterZehnMegabyte() throws IOException {
		UUID eigenes = bankkonto(nutzer, false);
		var zufall = new Random(320);
		String[] namen = {"REWE MARKT GMBH", "Stadtwerke Musterstadt", "Amazon EU S.a.r.l.", "Lohn / Gehalt",
				"DB Fernverkehr AG", "Apotheke am Markt", "PayPal Europe S.a.r.l. et Cie S.C.A", "Miete"};
		List<Object[]> zeilen = new ArrayList<>();
		for (int i = 0; i < 20_000; i++) {
			String verwendungszweck = "%s Referenz %016d Mandat %s Kartenzahlung %s".formatted(
					namen[zufall.nextInt(namen.length)], zufall.nextLong(1L << 53), UUID.randomUUID(),
					LocalDate.of(2020, 1, 1).plusDays(zufall.nextInt(2500)));
			zeilen.add(new Object[] {UUID.randomUUID(), haushalt, eigenes,
					Date.valueOf(LocalDate.of(2020, 1, 1).plusDays(i / 10)),
					BigDecimal.valueOf(zufall.nextLong(-500_000, 500_000), 2).add(new BigDecimal("0.01")),
					namen[zufall.nextInt(namen.length)], verwendungszweck});
		}
		jdbcTemplate.batchUpdate("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name_laut_bank, verwendungszweck,
				    herkunft, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, ?, ?, ?, 'IMPORT', 0, now(), now())""", zeilen);

		Exportdatei buchungen = dateien().getFirst();

		assertThat(buchungen.zeilen()).hasSize(20_000);
		assertThat(gepackt(buchungen)).isLessThan(10_000_000);
	}

	private List<Exportdatei> dateien() {
		return HaushaltKontext.fuer(haushalt, () -> transaktion.execute(status -> export.dateien(haushalt, nutzer)));
	}

	private static int gepackt(Exportdatei datei) throws IOException {
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
			zip.putNextEntry(new ZipEntry(datei.name() + ".csv"));
			zip.write(("\uFEFF" + datei.csv()).getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}
		return bytes.size();
	}

	private UUID bankkonto(UUID inhaber, boolean sichtbar) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO bankkonto (id, haushalt_id, bank_schluessel, name, kontotyp, waehrung, iban,
				    inhaber_nutzer_id, sichtbar_fuer_haushalt, version, angelegt_am, geaendert_am)
				VALUES (?, ?, 'ING', 'Konto', 'GIROKONTO', 'EUR', ?, ?, ?, 0, now(), now())""")
				.params(id, haushalt, Testibans.deutsch(Testibans.ING, kontonummer++), inhaber, sichtbar)
				.update();
		return id;
	}

	private UUID buchung(UUID bankkonto, LocalDate datum, BigDecimal betrag, String name, String nameLautBank,
			String verwendungszweck, String herkunft) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name, name_laut_bank,
				    verwendungszweck, herkunft, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, now(), now())""")
				.params(id, haushalt, bankkonto, datum, betrag, name, nameLautBank, verwendungszweck, herkunft)
				.update();
		return id;
	}

	private void kontostand(UUID bankkonto, LocalDate datum, BigDecimal betrag) {
		jdbc.sql("""
				INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, datum, betrag, quelle, version,
				    angelegt_am, geaendert_am)
				VALUES (gen_random_uuid(), ?, ?, ?, ?, 'EINGABE', 0, now(), now())""")
				.params(haushalt, bankkonto, datum, betrag)
				.update();
	}

}
