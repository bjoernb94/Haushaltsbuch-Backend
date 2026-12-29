package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.ZusammenfuehrungTests.datei;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.ZusammenfuehrungTests.zeile;
import static org.assertj.core.api.Assertions.assertThat;

/** Die Auswahl je Datei und Dublette ({@link Dateiauswahlen}), mit festen Dubletten. */
class DateiauswahlenTests {

	private static final LocalDate TAG = LocalDate.of(2026, 11, 10);

	private static final List<Vorschaudatei> DATEIEN = List.of(datei(zeile(TAG, "-3.33"), zeile(TAG, "-7.00")));

	@Test
	void dateiAusLauterDublettenIstVoreingestelltAusgelassen() {
		var auswahlen = Dateiauswahlen.waehlen(DATEIEN, alleDubletten(Treffer.EINDEUTIG), List.of(0), List.of());

		assertThat(auswahlen.auswahl(0)).isEqualTo(Dateiauswahl.AUSLASSEN);
	}

	/** Erst die Datei bringt eine Buchung von Hand in einen Auszug. */
	@Test
	void trefferMitBuchungVonHandMachtKeineDateiAusLauterDubletten() {
		var auswahlen = Dateiauswahlen.waehlen(DATEIEN, alleDubletten(Treffer.UNSICHER_VON_HAND), List.of(0),
				List.of(new Vorschauberechnung.Dateieingabe(0, Dateiauswahl.AUSLASSEN, List.of())));

		assertThat(auswahlen.auswahl(0)).isEqualTo(Dateiauswahl.ZUSAMMENFUEHREN);
	}

	@Test
	void einzelneAuswahlVorDerAuswahlDerDatei() {
		var auswahlen = Dateiauswahlen.waehlen(DATEIEN, alleDubletten(Treffer.UNSICHER_VON_HAND), List.of(0),
				List.of(new Vorschauberechnung.Dateieingabe(0, Dateiauswahl.BEIDE_BEHALTEN,
						List.of(new Vorschau.Einzeln(1, Dublettenauswahl.ZUSAMMENFUEHREN)))));

		assertThat(auswahlen.einzelauswahl(0, 0)).isEqualTo(Dublettenauswahl.BEIDE_BEHALTEN);
		assertThat(auswahlen.einzelauswahl(0, 1)).isEqualTo(Dublettenauswahl.ZUSAMMENFUEHREN);
	}

	@Test
	void dateiOhneZeitraumHatKeineAuswahl() {
		var auswahlen = Dateiauswahlen.waehlen(DATEIEN, alleDubletten(Treffer.EINDEUTIG), List.of(), List.of());

		assertThat(auswahlen.auswahl(0)).isNull();
		assertThat(auswahlen.ausgelassen(0)).isFalse();
	}

	private static Dublettenabgleich.Ergebnis alleDubletten(Treffer treffer) {
		var gegenstueck = new Dublettenabgleich.Gegenstueck(0, null);
		return new Dublettenabgleich.Ergebnis(List.of(0), Map.of(
				new Dublettenabgleich.Stelle(0, 0), new Dublettenabgleich.Dublette(treffer, gegenstueck),
				new Dublettenabgleich.Stelle(0, 1), new Dublettenabgleich.Dublette(treffer, gegenstueck)));
	}

}
