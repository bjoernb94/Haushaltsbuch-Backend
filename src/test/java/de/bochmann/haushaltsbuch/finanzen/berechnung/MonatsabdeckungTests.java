package de.bochmann.haushaltsbuch.finanzen.berechnung;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Welche Monate die Auszüge ganz abdecken (KO-8, KS-15) und was in ihnen gebucht ist. */
class MonatsabdeckungTests {

	private static Auszug pdf(String von, String bis) {
		return new Auszug("Kontoauszug.pdf", LocalDate.parse(von), LocalDate.parse(bis), null, null, false, false);
	}

	private static Auszug csv(String von, String bis) {
		return new Auszug("Umsatzanzeige.csv", LocalDate.parse(von), LocalDate.parse(bis), null, null, false, true);
	}

	private static List<YearMonth> abgedeckt(Auszug... auszuege) {
		List<Auszug> liste = List.of(auszuege);
		return Monatsabdeckung.abgedeckteMonate(liste, Kontoberechnung.werte(List.of(), liste, null));
	}

	private static YearMonth monat(String monat) {
		return YearMonth.parse(monat);
	}

	@Test
	void ohneAuszugKeinMonat() {
		assertThat(abgedeckt()).isEmpty();
	}

	@Test
	void pdfDecktGanzeMonateAb() {
		assertThat(abgedeckt(pdf("2026-10-01", "2026-10-31"), pdf("2026-11-01", "2026-11-30")))
				.containsExactly(monat("2026-10"), monat("2026-11"));
	}

	@Test
	void halberMonatAusPdfZaehltNicht() {
		assertThat(abgedeckt(pdf("2026-10-01", "2026-11-15"))).containsExactly(monat("2026-10"));
	}

	/** KS-15: Erster und letzter Monat einer CSV zählen nur mit Daten davor und danach. */
	@Test
	void csvOhneNachbarnNurDieMonateDazwischen() {
		assertThat(abgedeckt(csv("2026-09-03", "2026-12-20"))).containsExactly(monat("2026-10"), monat("2026-11"));
	}

	/** Tage ohne Buchung am Monatsanfang oder -ende (Wochenende) schaden nicht, wenn Daten davor und danach liegen. */
	@Test
	void csvMonatMitDatenDavorUndDanach() {
		assertThat(abgedeckt(csv("2026-10-05", "2026-10-28"), csv("2026-11-03", "2026-11-27"),
				csv("2026-12-02", "2026-12-20")))
				.containsExactly(monat("2026-11"));
	}

	@Test
	void pdfDavorReichtFuerDenErstenCsvMonat() {
		assertThat(abgedeckt(pdf("2026-09-01", "2026-09-30"), csv("2026-10-05", "2026-11-03")))
				.containsExactly(monat("2026-09"), monat("2026-10"));
	}

	/** KS-14: Weichen die Salden an einer Lücke ab, fehlen deren Tage, und der Monat zählt nicht. */
	@Test
	void monatMitFehlendemZeitraumZaehltNicht() {
		var september = new Auszug("Kontoauszug.pdf", LocalDate.parse("2026-09-01"), LocalDate.parse("2026-09-30"),
				null, new BigDecimal("100.00"), false, false);
		var csv = new Auszug("Umsatzanzeige.csv", LocalDate.parse("2026-10-10"), LocalDate.parse("2026-11-30"),
				new BigDecimal("150.00"), null, false, true);

		assertThat(abgedeckt(september, csv)).containsExactly(monat("2026-09"), monat("2026-11"));
	}

	/** KO-8: aus Auszügen und von Hand, nur der Monat; Ausgaben mit Vorzeichen. */
	@Test
	void bilanzDesMonats() {
		var buchungen = List.of(
				new Kontobuchung(LocalDate.parse("2026-10-31"), new BigDecimal("-5.00"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.parse("2026-11-01"), new BigDecimal("2500.00"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.parse("2026-11-15"), new BigDecimal("-42.50"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.parse("2026-11-30"), new BigDecimal("-7.50"), Buchungsherkunft.VON_HAND),
				new Kontobuchung(LocalDate.parse("2026-12-01"), new BigDecimal("100.00"), Buchungsherkunft.IMPORT));

		Monatsbilanz bilanz = Monatsabdeckung.bilanz(buchungen, monat("2026-11"));

		assertThat(bilanz).isEqualTo(new Monatsbilanz(monat("2026-11"), new BigDecimal("2500.00"),
				new BigDecimal("-50.00")));
		assertThat(bilanz.veraenderung()).isEqualByComparingTo("2450.00");
	}

	@Test
	void bilanzOhneBuchungenNull() {
		assertThat(Monatsabdeckung.bilanz(List.of(), monat("2026-11")))
				.isEqualTo(new Monatsbilanz(monat("2026-11"), new BigDecimal("0.00"), new BigDecimal("0.00")));
	}

}
