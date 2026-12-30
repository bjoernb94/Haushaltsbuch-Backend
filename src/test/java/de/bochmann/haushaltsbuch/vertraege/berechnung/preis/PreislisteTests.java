package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PreislisteTests {

	private static final LocalDate HEUTE = LocalDate.of(2026, 11, 1);

	private static LocalDate d(String iso) {
		return LocalDate.parse(iso);
	}

	/** Ab Beginn 01.01.2026 10 €, ab 01.03.2026 12 €, angekündigt ab 01.01.2027 15 €; absichtlich unsortiert. */
	private final Preisliste preise = new Preisliste(List.of(
			new Preis(d("2027-01-01"), geld("15.00")),
			new Preis(d("2026-01-01"), geld("10.00")),
			new Preis(d("2026-03-01"), geld("12.00"))));

	@Test
	void sortiertNachGueltigAb() {
		assertThat(preise.preise()).extracting(Preis::gueltigAb)
				.containsExactly(d("2026-01-01"), d("2026-03-01"), d("2027-01-01"));
	}

	@Test
	void preisAmTagGiltAbGueltigAb() {
		assertThat(preise.am(d("2026-02-28"))).isEqualTo(geld("10.00"));
		assertThat(preise.am(d("2026-03-01"))).isEqualTo(geld("12.00"));
		assertThat(preise.am(HEUTE)).isEqualTo(geld("12.00"));
		assertThat(preise.am(d("2027-06-01"))).isEqualTo(geld("15.00"));
	}

	/** Vor dem ersten Eintrag gilt der erste, z.&nbsp;B. als aktueller Preis eines Vertrags, der erst später beginnt. */
	@Test
	void vorDemErstenEintragGiltDerErste() {
		var spaeter = new Preisliste(List.of(new Preis(d("2026-06-01"), geld("10.00")),
				new Preis(d("2026-09-01"), geld("11.00"))));

		assertThat(spaeter.am(d("2026-01-01"))).isEqualTo(geld("10.00"));
	}

	@Test
	void naechsteAenderungIstDerEintragNachDemHeutigen() {
		assertThat(preise.naechsteAenderung(HEUTE))
				.contains(new Preisaenderung(d("2027-01-01"), geld("15.00"), Preisaenderungsart.ANGEKUENDIGT));
		assertThat(preise.naechsteAenderung(d("2027-01-01"))).isEmpty();
	}

	/** Beginnt der Vertrag erst in der Zukunft, ist der erste Eintrag schon der Betrag, keine Änderung. */
	@Test
	void ersterEintragInDerZukunftKeineAenderung() {
		var kuenftig = new Preisliste(List.of(new Preis(d("2027-01-01"), geld("10.00")),
				new Preis(d("2027-07-01"), geld("11.00"))));

		assertThat(kuenftig.am(HEUTE)).isEqualTo(geld("10.00"));
		assertThat(kuenftig.naechsteAenderung(HEUTE)).map(Preisaenderung::ab).contains(d("2027-07-01"));
	}

	/**
	 * Bei gleichem {@code gueltigAb} steht der bisherige Eintrag vor dem ergänzten. Für fällige Stufen kommt das
	 * nicht vor (sie liegen nach dem letzten Eintrag bis heute), die Reihenfolge der Preiszeilen ist trotzdem
	 * festgelegt.
	 */
	@Test
	void mitGleichemTagBisherigerZuerst() {
		var ergaenzt = preise.mit(List.of(new Preis(d("2026-03-01"), geld("13.00"), Preisherkunft.ERRECHNET)));

		assertThat(ergaenzt.preise()).extracting(Preis::betrag)
				.containsExactly(geld("10.00"), geld("12.00"), geld("13.00"), geld("15.00"));
	}

	@Test
	void summeJeAbbuchungMitIhremPreis() {
		assertThat(preise.summe(List.of(d("2026-02-01"), d("2026-03-01"), d("2027-01-01")))).isEqualTo(geld("37.00"));
		assertThat(preise.summe(List.of())).isEqualTo(geld("0.00"));
	}

	@Test
	void ohnePreiseUngueltig() {
		assertThatThrownBy(() -> new Preisliste(List.of())).isInstanceOf(IllegalArgumentException.class);
	}

}
