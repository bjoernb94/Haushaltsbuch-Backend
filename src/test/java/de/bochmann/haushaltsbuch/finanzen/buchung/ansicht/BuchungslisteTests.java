package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.BerechneteBuchungAntwort;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Berechnungsgrund;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategoriezeile;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kennzeichen, Monatswahl und Monate der Liste ohne Spring; das Zusammenspiel mit der Datenbank testet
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

	/**
	 * KO-12: Wählbar ist der älteste Monat mit einem Eintrag bis zum laufenden; Monate dazwischen ohne Eintrag auch,
	 * aber ohne Punkt. Ein Monat außerhalb gibt die Grenze, ohne Angabe kommt der laufende.
	 */
	@Test
	void monatswahlVomAeltestenBisZumLaufenden() {
		var wahl = Buchungsliste.monatswahl(List.of(LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 1),
				LocalDate.of(2026, 7, 31)), YearMonth.of(2026, 12));

		assertThat(wahl).isEqualTo(new Buchungsliste.Monatswahl(YearMonth.of(2026, 7), YearMonth.of(2026, 12),
				YearMonth.of(2026, 12), List.of(YearMonth.of(2026, 9), YearMonth.of(2026, 7))));
		assertThat(wahl.gewaehlt(null)).isEqualTo(YearMonth.of(2026, 12));
		assertThat(wahl.gewaehlt(YearMonth.of(2026, 8))).isEqualTo(YearMonth.of(2026, 8));
		assertThat(wahl.gewaehlt(YearMonth.of(2020, 1))).isEqualTo(YearMonth.of(2026, 7));
		assertThat(wahl.gewaehlt(YearMonth.of(2027, 1))).isEqualTo(YearMonth.of(2026, 12));
	}

	/** Eine Buchung nach heute verschiebt den letzten Monat; liegen alle danach, kommt ohne Angabe der erste. */
	@Test
	void monatswahlMitBuchungNachHeute() {
		var wahl = Buchungsliste.monatswahl(List.of(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 1, 15)),
				YearMonth.of(2026, 12));

		assertThat(wahl.erster()).isEqualTo(YearMonth.of(2027, 1));
		assertThat(wahl.letzter()).isEqualTo(YearMonth.of(2027, 2));
		assertThat(wahl.gewaehlt(null)).isEqualTo(YearMonth.of(2027, 1));
	}

	@Test
	void ohneBuchungenKeinMonat() {
		var wahl = Buchungsliste.monatswahl(List.of(), YearMonth.of(2026, 12));

		assertThat(wahl).isEqualTo(new Buchungsliste.Monatswahl(null, null, YearMonth.of(2026, 12), List.of()));
		assertThat(wahl.gewaehlt(null)).isNull();
		assertThat(wahl.gewaehlt(YearMonth.of(2026, 12))).isNull();
	}

	/**
	 * KO-2, KO-8: Einnahmen und Ausgaben aus den gespeicherten Buchungen; Anfangsbestand und Ausgleich zählen weder
	 * dort noch in der Summe. Ohne Buchungen {@code 0}, keine Summe.
	 */
	@Test
	void monatMitEinnahmenUndAusgaben() {
		LocalDate tag = LocalDate.of(2026, 11, 10);
		var anfangsbestand = MonatsbuchungAntwort.anfangsbestand(new KontostandAm(tag.minusDays(1),
				new BigDecimal("500")), new BerechneteBuchungAntwort(Berechnungsgrund.EINGEGEBENER_KONTOSTAND, null,
				null, null, null, null), Waehrung.EUR);
		List<MonatsbuchungAntwort> buchungen = List.of(gespeichert("2500", tag), gespeichert("-300.5", tag),
				gespeichert("-20", tag.plusDays(1)), anfangsbestand);

		var monat = Buchungsliste.monat(YearMonth.of(2026, 11), buchungen, Waehrung.EUR);
		assertThat(monat.summe()).isEqualTo("2179.50");
		assertThat(monat.einnahmen()).isEqualTo("2500.00");
		assertThat(monat.ausgaben()).isEqualTo("320.50");
		assertThat(monat.buchungen()).extracting(MonatsbuchungAntwort::betragMitVorzeichen)
				.containsExactly(new BigDecimal("-20.00"), new BigDecimal("2500.00"), new BigDecimal("-300.50"),
						new BigDecimal("500.00"));

		var leer = Buchungsliste.monat(YearMonth.of(2026, 8), List.of(), Waehrung.EUR);
		assertThat(leer).isEqualTo(new BuchungsmonatAntwort(YearMonth.of(2026, 8), null, new BigDecimal("0.00"),
				new BigDecimal("0.00"), List.of()));
	}

	/** AN-15: Mit Filter Liste und Summe nur aus den Treffern, Einnahmen und Ausgaben aus dem ganzen Monat. */
	@Test
	void monatMitFilter() {
		LocalDate tag = LocalDate.of(2026, 11, 10);
		var markt = gespeichert("-30", tag);
		var baecker = gespeichert("-12.5", tag.plusDays(1));
		List<MonatsbuchungAntwort> buchungen = List.of(markt, gespeichert("2500", tag), baecker);

		var monat = Buchungsliste.monat(YearMonth.of(2026, 11), buchungen,
				buchung -> buchung == markt || buchung == baecker, Waehrung.EUR);
		assertThat(monat.buchungen()).containsExactly(baecker, markt);
		assertThat(monat.summe()).isEqualTo("-42.50");
		assertThat(monat.einnahmen()).isEqualTo("2500.00");
		assertThat(monat.ausgaben()).isEqualTo("42.50");

		var ohneTreffer = Buchungsliste.monat(YearMonth.of(2026, 11), buchungen, buchung -> false, Waehrung.EUR);
		assertThat(ohneTreffer.buchungen()).isEmpty();
		assertThat(ohneTreffer.summe()).isNull();
		assertThat(ohneTreffer.einnahmen()).isEqualTo("2500.00");
	}

	/** Mit Filter nennt die Monatswahl nur die Monate mit Treffern; die Grenzen bleiben. */
	@Test
	void monatswahlNurMitTreffern() {
		var wahl = Buchungsliste.monatswahl(List.of(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 9, 5)),
				YearMonth.of(2026, 12));

		var gefiltert = wahl.nurMitTreffern(List.of(LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 1)));
		assertThat(gefiltert.erster()).isEqualTo(YearMonth.of(2026, 3));
		assertThat(gefiltert.letzter()).isEqualTo(YearMonth.of(2026, 12));
		assertThat(gefiltert.mitBuchungen()).containsExactly(YearMonth.of(2026, 9));
		assertThat(wahl.nurMitTreffern(List.of()).mitBuchungen()).isEmpty();
	}

	/** Die offenen gezählt, die Kategorien je einmal und sortiert. */
	@Test
	void kategorienstand() {
		LocalDate tag = LocalDate.of(2026, 11, 10);
		UUID a = new UUID(0, 1);
		UUID b = new UUID(0, 2);

		var stand = Buchungsliste.kategorienstand(List.of(new Kategoriezeile(tag, b), new Kategoriezeile(tag, null),
				new Kategoriezeile(tag, a), new Kategoriezeile(tag, b), new Kategoriezeile(tag, null)));
		assertThat(stand.anzahlOhneKategorie()).isEqualTo(2);
		assertThat(stand.kategorienImKonto()).containsExactly(a, b);
	}

	private static MonatsbuchungAntwort gespeichert(String betrag, LocalDate datum) {
		BigDecimal wert = new BigDecimal(betrag).setScale(2);
		return new MonatsbuchungAntwort(UUID.randomUUID(), 0L, Buchungsherkunft.IMPORT, null,
				Buchungsrichtung.aus(wert), wert.abs(), wert, datum, "Bank", "Bank", null, null, null, null, null, null, null,
				true, false, false, null);
	}

}
