package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kennzeichen und Seiten der Liste ohne Spring; das Zusammenspiel mit der Datenbank testet
 * {@link BuchungenAuflistenTests}.
 */
class BuchungslisteTests {

	private static final List<Auszugszeitraum> NOVEMBER = List.of(
			new Auszugszeitraum(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));

	/** KO-4: Von Hand in einem Zeitraum mit Auszug steht sie noch nicht darin, davor und danach ist sie „von Hand“. */
	@Test
	void kennzeichenVonHand() {
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.VON_HAND, LocalDate.of(2026, 11, 1), NOVEMBER))
				.isEqualTo(Buchungskennzeichen.NOCH_NICHT_IM_AUSZUG);
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.VON_HAND, LocalDate.of(2026, 11, 30), NOVEMBER))
				.isEqualTo(Buchungskennzeichen.NOCH_NICHT_IM_AUSZUG);
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.VON_HAND, LocalDate.of(2026, 12, 1), NOVEMBER))
				.isEqualTo(Buchungskennzeichen.VON_HAND_ERFASST);
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.VON_HAND, LocalDate.of(2026, 10, 31), NOVEMBER))
				.isEqualTo(Buchungskennzeichen.VON_HAND_ERFASST);
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.VON_HAND, LocalDate.of(2026, 11, 15), List.of()))
				.isEqualTo(Buchungskennzeichen.VON_HAND_ERFASST);
	}

	@Test
	void kennzeichenOhneVonHand() {
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.IMPORT, LocalDate.of(2026, 11, 15), NOVEMBER)).isNull();
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.ANFANGSBESTAND, LocalDate.of(2026, 10, 31), NOVEMBER))
				.isEqualTo(Buchungskennzeichen.AUTOMATISCH_BERECHNET);
		assertThat(Buchungsliste.kennzeichen(Buchungsherkunft.AUSGLEICH, LocalDate.of(2026, 11, 30), NOVEMBER))
				.isEqualTo(Buchungskennzeichen.AUTOMATISCH_BERECHNET);
	}

	/** Genau 50 Buchungen füllen eine Seite; der Monat mit Anfangsbestand allein zählt als Monat. */
	@Test
	void seiteEndetBeiFuenfzig() {
		List<LocalDate> tage = new ArrayList<>(Collections.nCopies(50, LocalDate.of(2026, 12, 5)));
		tage.add(LocalDate.of(2026, 11, 5));

		var seite = Buchungsliste.seite(tage, List.of(LocalDate.of(2026, 9, 30)), null);
		assertThat(seite).isEqualTo(new Buchungsliste.Seite(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
				YearMonth.of(2026, 11)));
		var naechste = Buchungsliste.seite(tage, List.of(LocalDate.of(2026, 9, 30)), YearMonth.of(2026, 11));
		assertThat(naechste).isEqualTo(new Buchungsliste.Seite(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 30),
				null));
	}

	@Test
	void ohneBuchungenKeineSeite() {
		assertThat(Buchungsliste.seite(List.of(), List.of(), null)).isNull();
		assertThat(Buchungsliste.seite(List.of(LocalDate.of(2026, 12, 5)), List.of(), YearMonth.of(2026, 11))).isNull();
	}

}
