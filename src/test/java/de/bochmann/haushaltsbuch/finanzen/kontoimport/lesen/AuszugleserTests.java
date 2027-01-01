package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.GelesenerAuszug;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import java.util.zip.DeflaterOutputStream;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO_IBAN;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.TAGESGELD_LEER;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.datei;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroMit;
import static org.assertj.core.api.Assertions.assertThat;

class AuszugleserTests {

	private static final Bank ING = new Bank("ING", "ING");

	private static Kontobezug konto(String iban, Waehrung waehrung, Bank bank) {
		return new Kontobezug(UUID.randomUUID(), waehrung, true, bank, iban, 0);
	}

	private static final Kontobezug GIROKONTO = konto(GIRO_IBAN, Waehrung.EUR, ING);

	private static Leseergebnis lesen(byte[] inhalt, Kontobezug konto) {
		return Auszugleser.lesen("umsaetze.csv", inhalt, konto);
	}

	@Test
	void liestCsvDerIng() {
		var ergebnis = lesen(datei(GIRO), GIROKONTO);

		assertThat(ergebnis).isInstanceOf(Leseergebnis.Gelesen.class);
		assertThat(ergebnis.format()).isEqualTo(Dateiformat.CSV);
		GelesenerAuszug auszug = ((Leseergebnis.Gelesen) ergebnis).auszug();
		assertThat(auszug.iban()).isEqualTo(GIRO_IBAN);
		assertThat(auszug.waehrung()).isEqualTo(Waehrung.EUR);
		assertThat(auszug.von()).isEqualTo(LocalDate.of(2026, 11, 2));
		assertThat(auszug.bis()).isEqualTo(LocalDate.of(2026, 11, 28));
		assertThat(auszug.endsaldo()).isEqualByComparingTo("1791.36");
		assertThat(auszug.zeilen()).hasSize(8);
		assertThat(auszug.zeilen().getFirst()).isEqualTo(new GelesenerAuszug.Zeile(LocalDate.of(2026, 11, 2),
				new BigDecimal("-85.00"), "Stadtwerke Musterstadt GmbH", "Abschlag Strom Vertrag 4711",
				new Bankangaben("Lastschrift", null, null, null)));
		assertThat(auszug.zeilen().getLast().betrag()).isEqualTo(new BigDecimal("-100.00"));
	}

	/** Die CSV der ING nennt Buchungstext und Referenz, kein Mandat und keine IBAN der Gegenseite. */
	@Test
	void liestBuchungstextUndReferenzAusDerCsv() {
		GelesenerAuszug auszug = ((Leseergebnis.Gelesen) lesen(datei(GIRO), GIROKONTO)).auszug();

		assertThat(auszug.zeilen()).filteredOn(zeile -> zeile.betrag().compareTo(new BigDecimal("-1249.99")) == 0)
				.singleElement().extracting(GelesenerAuszug.Zeile::bankangaben)
				.isEqualTo(new Bankangaben("Lastschrift", null, "1000000000001", null));
	}

	@Test
	void ohneBuchungenGelesenOhneZeitraum() {
		var ergebnis = lesen(datei(TAGESGELD_LEER), konto(Testibans.deutsch(Testibans.ING, 5550001234L),
				Waehrung.EUR, ING));

		assertThat(ergebnis).isInstanceOf(Leseergebnis.Gelesen.class);
		GelesenerAuszug auszug = ((Leseergebnis.Gelesen) ergebnis).auszug();
		assertThat(auszug.zeilen()).isEmpty();
		assertThat(auszug.von()).isNull();
	}

	/** LE-4: Die IBAN entscheidet, auch vor der Währung. */
	@Test
	void andereIbanIstAnderesKonto() {
		var ergebnis = lesen(datei(GIRO), konto(Testibans.deutsch(Testibans.ING, 1L), Waehrung.USD, ING));

		assertThat(ergebnis).isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.ANDERES_KONTO, Dateiformat.CSV,
				"Die IBAN der Datei ist nicht die des Kontos."));
	}

	@Test
	void andereWaehrungAlsDasKonto() {
		assertThat(lesen(datei(GIRO), konto(GIRO_IBAN, Waehrung.USD, ING))).isEqualTo(new Leseergebnis.Ausgelassen(
				Dateiergebnis.ANDERE_WAEHRUNG, Dateiformat.CSV, "Die Datei ist in EUR, das Konto in USD."));
	}

	@Test
	void unbekannteWaehrungIstAndereWaehrung() {
		assertThat(lesen(giroMit(";EUR", ";XAU"), GIROKONTO).ergebnis()).isEqualTo(Dateiergebnis.ANDERE_WAEHRUNG);
	}

	/** Ohne IBAN muss der Leser zur Bank des Kontos gehören. */
	@Test
	void ohneIbanFremdeBankIstUnbekanntesFormat() {
		byte[] ohneIban = giroMit("IBAN;DE02 5001 0517 0137 0750 30\n", "");
		var deutscheBank = konto(Testibans.deutsch(Testibans.DEUTSCHE_BANK, 1L), Waehrung.EUR,
				new Bank("DEUTSCHE_BANK", "Deutsche Bank"));

		assertThat(lesen(ohneIban, deutscheBank)).isEqualTo(new Leseergebnis.Ausgelassen(
				Dateiergebnis.UNBEKANNTES_FORMAT, Dateiformat.CSV,
				"Die Datei ohne IBAN ist von der Bank ING, das Konto bei DEUTSCHE_BANK."));
		assertThat(lesen(ohneIban, GIROKONTO).ergebnis()).isEqualTo(Dateiergebnis.GELESEN);
	}

	@Test
	void unbekanntesFormat() {
		assertThat(lesen("kein Kontoauszug".getBytes(StandardCharsets.UTF_8), GIROKONTO))
				.isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.UNBEKANNTES_FORMAT, null,
						"Die Datei ist weder PDF noch CSV noch camt.053."));
	}

	/** Eine PDF, deren Datenstrom entpackt größer ist, als die Bibliothek zulässt (64 MB). */
	@Test
	void kompressionsbombeIstZuUmfangreich() throws IOException {
		var pdf = new ByteArrayOutputStream();
		pdf.write("%PDF-1.7\n1 0 obj\n<</Filter /FlateDecode>>\nstream\r\n".getBytes(StandardCharsets.US_ASCII));
		try (var packer = new DeflaterOutputStream(pdf)) {
			byte[] block = new byte[64 * 1024];
			for (int i = 0; i < 1025; i++) {
				packer.write(block);
			}
		}

		assertThat(lesen(pdf.toByteArray(), GIROKONTO).ergebnis()).isEqualTo(Dateiergebnis.ZU_UMFANGREICH);
	}

	/** Die Meldung kommt aus der Bibliothek. */
	@Test
	void kaputteCsvIstNichtLesbar() {
		assertThat(lesen(giroMit("-85,00;EUR", "-85,0x;EUR"), GIROKONTO)).isEqualTo(new Leseergebnis.Ausgelassen(
				Dateiergebnis.NICHT_LESBAR, null, "Ein Betrag in Zeile 22 ist kein Betrag."));
	}

	/** Mehr als die Spalte der Buchung fasst. */
	@Test
	void zuLangerVerwendungszweckIstNichtLesbar() {
		assertThat(lesen(giroMit("Abschlag Strom Vertrag 4711", "x".repeat(Buchung.VERWENDUNGSZWECK + 1)),
				GIROKONTO)).isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.NICHT_LESBAR, Dateiformat.CSV,
				"Ein Text einer Buchung ist länger als %d Zeichen.".formatted(Buchung.VERWENDUNGSZWECK)));
	}

	@Test
	void zuLangerBuchungstextIstNichtLesbar() {
		assertThat(lesen(giroMit("Wertpapierkauf", "x".repeat(Bankangaben.BUCHUNGSTEXT + 1)), GIROKONTO))
				.isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.NICHT_LESBAR, Dateiformat.CSV,
						"Ein Text einer Buchung ist länger als %d Zeichen.".formatted(Bankangaben.BUCHUNGSTEXT)));
	}

	@Test
	void zuLangeReferenzIstNichtLesbar() {
		assertThat(lesen(giroMit(";1000000000001;", ";" + "1".repeat(Bankangaben.REFERENZ + 1) + ";"), GIROKONTO)
				.ergebnis()).isEqualTo(Dateiergebnis.NICHT_LESBAR);
	}

	@Test
	void zuLangerNameIstNichtLesbar() {
		assertThat(lesen(giroMit("Stadtwerke Musterstadt GmbH", "x".repeat(Buchung.NAME + 1)), GIROKONTO)
				.ergebnis()).isEqualTo(Dateiergebnis.NICHT_LESBAR);
	}

	@Test
	void datumAusserhalbDerGrenzenIstNichtLesbar() {
		assertThat(lesen(giroMit("02.11.2026;02.11.2026", "02.11.1899;02.11.1899"), GIROKONTO))
				.isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.NICHT_LESBAR, Dateiformat.CSV,
						"Ein Datum liegt nicht zwischen 1900-01-01 und %s.".formatted(PlausiblesDatum.BIS)));
	}

	/** 18 Stellen vor dem Komma liest die Bibliothek noch, eine Buchung fasst 17. */
	@Test
	void betragZuGrossIstNichtLesbar() {
		assertThat(lesen(giroMit("-85,00;EUR", "-123.456.789.012.345.678;EUR"), GIROKONTO))
				.isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.NICHT_LESBAR, Dateiformat.CSV,
						"Ein Betrag hat mehr als 17 Vorkommastellen."));
	}

	/** In isländischen Kronen gibt es keine Nachkommastellen; „-85,00“ ist trotzdem ein ganzer Betrag. */
	@Test
	void nachkommastellenDerWaehrung() {
		var krone = konto(GIRO_IBAN, Waehrung.ISK, ING);

		assertThat(lesen(giroMit(";EUR", ";ISK"), krone)).isEqualTo(new Leseergebnis.Ausgelassen(
				Dateiergebnis.NICHT_LESBAR, Dateiformat.CSV, "Ein Betrag hat mehr als 0 Nachkommastellen."));
		byte[] ganze = giroMit(";EUR", ";ISK");
		String text = new String(ganze, StandardCharsets.ISO_8859_1).replaceAll(",([0-9]{2});ISK", ",00;ISK");
		assertThat(lesen(text.getBytes(StandardCharsets.ISO_8859_1), krone).ergebnis())
				.isEqualTo(Dateiergebnis.GELESEN);
	}

}
