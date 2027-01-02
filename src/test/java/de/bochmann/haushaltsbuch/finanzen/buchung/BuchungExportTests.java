package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Buchungen und ihre Kontoauszüge im Datenexport, nur aus Konten, die der Nutzer sieht. */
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

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	private final UUID haushalt = UUID.randomUUID();

	private final UUID nutzer = UUID.randomUUID();

	private long kontonummer = 1;

	@Test
	void exportiertBuchungenSichtbarerKonten() {
		UUID eigenes = bankkonto(nutzer, false);
		UUID privatesEinesAnderen = bankkonto(UUID.randomUUID(), false);
		UUID buchung = buchung(eigenes, LocalDate.of(2026, 12, 18), new BigDecimal("-42.00"), "Konzertkarten", null,
				"Reihe 3", "VON_HAND");
		UUID ausAuszug = buchung(eigenes, LocalDate.of(2026, 12, 19), new BigDecimal("-23.45"), null,
				"REWE MARKT GMBH", null, "IMPORT");
		UUID kategorie = UUID.randomUUID();
		jdbc.sql("UPDATE buchung SET buchungstext = 'Lastschrift', mandat = 'M-1', referenz = 'R-1',"
				+ " gegen_iban = 'DE02500105170137075030', kategorie_id = ?, kategorie_herkunft = 'VON_HAND'"
				+ " WHERE id = ?").params(kategorie, ausAuszug).update();
		buchung(privatesEinesAnderen, LocalDate.of(2026, 12, 18), BigDecimal.TEN, "Privat", null, null, "VON_HAND");

		List<Exportdatei> dateien = dateien();

		assertThat(dateien).extracting(Exportdatei::name).containsExactly("buchungen", "buchungen_kontoauszuege");
		String buchungen = dateien.get(0).csv();
		assertThat(buchungen.lines().toList()).hasSize(3);
		assertThat(buchungen.lines().findFirst().orElseThrow()).endsWith(
				",urspruenglicher_name,buchungstext,mandat,referenz,gegen_iban,kategorie_id,kategorie_herkunft");
		assertThat(buchungen.lines().skip(1).findFirst().orElseThrow()).startsWith(buchung + "," + eigenes
				+ ",2026-12-18,-42.00,EUR,Konzertkarten,,Reihe 3,VON_HAND,").endsWith(",,,,,,,,");
		assertThat(buchungen).contains(",2026-12-19,-23.45,EUR,,REWE MARKT GMBH,,IMPORT,")
				.contains(",Lastschrift,M-1,R-1,DE02500105170137075030," + kategorie + ",VON_HAND")
				.doesNotContain("Privat");
		assertThat(dateien.get(1).csv().lines().toList()).containsExactly("buchung_id,kontoauszug_id");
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

	/**
	 * Die Kontoauszüge der Buchungen lädt Hibernate gebündelt ({@code default_batch_fetch_size}), nicht mit einer
	 * Abfrage je Buchung (#373). Die Statistik ist nur in diesem Test an, im gemeinsamen Kontext.
	 */
	@Test
	void liestDieKontoauszuegeAllerBuchungenMitWenigenAbfragen() {
		UUID eigenes = bankkonto(nutzer, false);
		UUID ersterAuszug = kontoauszug(eigenes);
		UUID zweiterAuszug = kontoauszug(eigenes);
		for (int i = 0; i < 50; i++) {
			UUID buchung = buchung(eigenes, LocalDate.of(2026, 12, 1).plusDays(i % 28), BigDecimal.valueOf(-i - 1),
					null, "Händler " + i, null, "IMPORT");
			zuordnen(buchung, ersterAuszug);
			if (i % 2 == 0) {
				zuordnen(buchung, zweiterAuszug);
			}
		}
		Statistics statistik = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistik.clear();
		statistik.setStatisticsEnabled(true);
		List<Exportdatei> dateien;
		try {
			dateien = dateien();
		}
		finally {
			statistik.setStatisticsEnabled(false);
		}

		assertThat(dateien.get(1).zeilen()).hasSize(75);
		assertThat(statistik.getCollectionStatistics(Buchung.class.getName() + ".kontoauszuege").getFetchCount())
				.isPositive().isLessThanOrEqualTo(5);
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

	/** Ein übernommener Kontoauszug in einem eigenen Import, wie die Übernahme ihn hinterlässt. */
	private UUID kontoauszug(UUID bankkonto) {
		UUID importId = UUID.randomUUID();
		UUID dateiId = UUID.randomUUID();
		UUID auszugId = UUID.randomUUID();
		Timestamp jetzt = Timestamp.from(Instant.now());
		jdbc.sql("""
				INSERT INTO kontoimport (id, haushalt_id, bankkonto_id, zustand, fehlversuche, letzte_aenderung_am,
				    version, angelegt_am, geaendert_am, uebernommen_am)
				VALUES (?, ?, ?, 'UEBERNOMMEN', 0, ?, 0, ?, ?, ?)""")
				.params(importId, haushalt, bankkonto, jetzt, jetzt, jetzt, jetzt)
				.update();
		jdbc.sql("""
				INSERT INTO kontoimport_datei (id, haushalt_id, kontoimport_id, name, groesse, pruefsumme, format,
				    ergebnis, leseversuche, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, 'Auszug.csv', 1, ?, 'CSV', 'GELESEN', 1, 0, ?, ?)""")
				.params(dateiId, haushalt, importId, "0".repeat(64), jetzt, jetzt)
				.update();
		jdbc.sql("""
				INSERT INTO kontoauszug (id, haushalt_id, kontoimport_datei_id, von, bis, version, angelegt_am,
				    geaendert_am)
				VALUES (?, ?, ?, ?, ?, 0, ?, ?)""")
				.params(auszugId, haushalt, dateiId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), jetzt,
						jetzt)
				.update();
		return auszugId;
	}

	private void zuordnen(UUID buchung, UUID kontoauszug) {
		jdbc.sql("INSERT INTO buchung_kontoauszug (buchung_id, kontoauszug_id) VALUES (?, ?)")
				.params(buchung, kontoauszug)
				.update();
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

}
