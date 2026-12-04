package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Vertragsende 31.05.2026. Gleiche Währung und kein zweiter Preis am Tag prüfen die {@link Vertragsregeln} (siehe
 * {@code VertragWiederaufnahmeTests}).
 */
class WiederaufnahmeregelnTests {

	private static final LocalDate VERTRAGSENDE = LocalDate.of(2026, 5, 31);

	private record Angabe(LocalDate datum, LocalDate laufzeitende, Verlaengerung verlaengerung)
			implements Wiederaufnahmeangabe {
	}

	private static Angabe am(String datum) {
		return new Angabe(LocalDate.parse(datum), null, Verlaengerung.MONATLICH);
	}

	private static void verstoss(Executable pruefung, String feld, String code) {
		var fehler = assertThrows(UngueltigeEingabeException.class, pruefung);
		assertThat(fehler.getVerstoesse().getFirst().feld()).isEqualTo(feld);
		assertThat(fehler.getVerstoesse().getFirst().code()).isEqualTo(code);
	}

	@Test
	void nachDemVertragsende() {
		var fehler = assertThrows(UngueltigeEingabeException.class,
				() -> Wiederaufnahmeregeln.pruefe(am("2026-05-31"), true, VERTRAGSENDE));

		assertThat(fehler.getVerstoesse().getFirst().feld()).isEqualTo("datum");
		assertThat(fehler.getVerstoesse().getFirst().code()).isEqualTo("NachVertragsende");
		assertThat(fehler.getVerstoesse().getFirst().parameter()).isEqualTo(Map.of("vertragsende", VERTRAGSENDE));
		assertThatCode(() -> Wiederaufnahmeregeln.pruefe(am("2026-06-01"), true, VERTRAGSENDE))
				.doesNotThrowAnyException();
	}

	/** Kündbare brauchen eine Verlängerung und ohne sie ein Laufzeitende; nicht kündbare ignorieren beides. */
	@Test
	void verlaengerungBeiKuendbaren() {
		var ohne = new Angabe(LocalDate.of(2026, 6, 1), null, null);
		var keine = new Angabe(LocalDate.of(2026, 6, 1), null, Verlaengerung.KEINE);

		verstoss(() -> Wiederaufnahmeregeln.pruefe(ohne, true, VERTRAGSENDE), "verlaengerung", "NotNull");
		verstoss(() -> Wiederaufnahmeregeln.pruefe(keine, true, VERTRAGSENDE), "verlaengerung",
				"LaufzeitendeBeiEnde");
		assertThatCode(() -> Wiederaufnahmeregeln.pruefe(ohne, false, VERTRAGSENDE)).doesNotThrowAnyException();
		assertThatCode(() -> Wiederaufnahmeregeln.pruefe(keine, false, VERTRAGSENDE)).doesNotThrowAnyException();
	}

	@Test
	void laufzeitendeNichtVorDemDatum() {
		var angabe = new Angabe(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 31), Verlaengerung.MONATLICH);

		var fehler = assertThrows(UngueltigeEingabeException.class,
				() -> Wiederaufnahmeregeln.pruefe(angabe, true, VERTRAGSENDE));

		// Wie LaufzeitendeNachBeginn am Vertrag, mit der Wiederaufnahme als Beginn.
		assertThat(fehler.getVerstoesse()).containsExactly(new Verstoss("laufzeitende", "LaufzeitendeNachBeginn",
				Map.of("beginn", angabe.datum())));
	}

}
